package com.anastasia.Anastasia_BackEnd.modules.publiccontact.service;

import com.anastasia.Anastasia_BackEnd.common.email.EmailAttachment;
import com.anastasia.Anastasia_BackEnd.common.email.EmailDeliveryService;
import com.anastasia.Anastasia_BackEnd.common.email.OutboundEmail;
import com.anastasia.Anastasia_BackEnd.modules.publiccontact.dto.PublicContactRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.HtmlUtils;

import java.util.Map;
import java.util.Locale;
import java.util.Set;

import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE;

@Slf4j
@Service
public class PublicContactService {

    private static final long MAX_ATTACHMENT_BYTES = 10L * 1024L * 1024L;
    private static final int MAX_ATTACHMENT_FILENAME_LENGTH = 180;
    // This public upload path does not have malware scanning. Keep the accepted types narrow
    // until a scanning/quarantine pipeline exists.
    private static final Set<String> ALLOWED_FILE_EXTENSIONS =
            Set.of("pdf", "png", "jpg", "jpeg");
    private static final Map<String, Set<String>> ALLOWED_CONTENT_TYPES = Map.of(
            "pdf", Set.of("application/pdf"),
            "png", Set.of("image/png"),
            "jpg", Set.of("image/jpeg"),
            "jpeg", Set.of("image/jpeg")
    );

    private final EmailDeliveryService emailDeliveryService;
    private final TurnstileVerificationService turnstileVerificationService;
    private final String fromEmail;
    private final String recipientEmail;

    public PublicContactService(
            EmailDeliveryService emailDeliveryService,
            TurnstileVerificationService turnstileVerificationService,
            @Value("${app.email.from-address:noreply@anastasisapp.com}") String fromEmail,
            @Value("${app.public.contact.recipient-email:support@anastasisapp.com}") String recipientEmail
    ) {
        this.emailDeliveryService = emailDeliveryService;
        this.turnstileVerificationService = turnstileVerificationService;
        this.fromEmail = fromEmail;
        this.recipientEmail = recipientEmail == null ? "" : recipientEmail.trim();
    }

    public void submit(PublicContactRequest request, String remoteIp) {
        if (request.isTextPermission() && !StringUtils.hasText(request.getPhone())) {
            throw new IllegalArgumentException("Add a phone number if you want to receive text messages.");
        }
        if (!StringUtils.hasText(recipientEmail)) {
            throw new ResponseStatusException(
                    SERVICE_UNAVAILABLE,
                    "Public contact intake is not configured on the server."
            );
        }

        turnstileVerificationService.verify(request.getTurnstileToken(), remoteIp);
        validateAttachment(request.getDocument());
        sendEmail(request);
    }

    private void sendEmail(PublicContactRequest request) {
        try {
            OutboundEmail.OutboundEmailBuilder email = OutboundEmail.builder()
                    .fromName("Anastasis")
                    .fromAddress(fromEmail.trim())
                    .to(recipientEmail)
                    .replyTo(request.getEmail().trim())
                    .subject(buildSubject(request))
                    .textBody(buildTextBody(request))
                    .htmlBody(buildHtmlBody(request));
            MultipartFile document = request.getDocument();
            if (document != null && !document.isEmpty()) {
                email.attachments(java.util.List.of(new EmailAttachment(
                        safeFileName(document),
                        normalizedContentType(document),
                        document.getBytes()
                )));
            }
            emailDeliveryService.send(email.build());
            log.info("Public contact request submitted for church={} email={}",
                    request.getChurchName(), request.getEmail());
        } catch (Exception ex) {
            log.error("Failed to send public contact request email", ex);
            throw new ResponseStatusException(
                    SERVICE_UNAVAILABLE,
                    "Contact submission is temporarily unavailable."
            );
        }
    }

    private void validateAttachment(MultipartFile document) {
        if (document == null || document.isEmpty()) {
            return;
        }

        String fileName = normalizedOriginalFilename(document);
        if (!StringUtils.hasText(fileName)) {
            throw new ResponseStatusException(
                    BAD_REQUEST,
                    "Attachment filename is required."
            );
        }

        if (fileName.length() > MAX_ATTACHMENT_FILENAME_LENGTH) {
            throw new ResponseStatusException(
                    BAD_REQUEST,
                    "Attachment filename is too long."
            );
        }

        if (containsControlCharacters(fileName)) {
            throw new ResponseStatusException(
                    BAD_REQUEST,
                    "Attachment filename contains unsupported characters."
            );
        }

        if (document.getSize() > MAX_ATTACHMENT_BYTES) {
            throw new ResponseStatusException(
                    BAD_REQUEST,
                    "Attachment exceeds the 10 MB upload limit."
            );
        }

        String extension = extensionOf(fileName);
        if (!ALLOWED_FILE_EXTENSIONS.contains(extension)) {
            throw new ResponseStatusException(
                    BAD_REQUEST,
                    "Attachment type is not supported."
            );
        }

        String contentType = normalizedContentType(document);
        if (StringUtils.hasText(contentType) && !ALLOWED_CONTENT_TYPES.getOrDefault(extension, Set.of()).contains(contentType)) {
            throw new ResponseStatusException(
                    BAD_REQUEST,
                    "Attachment content type does not match the file extension."
            );
        }
    }

    private String buildSubject(PublicContactRequest request) {
        return "[Public Contact] " + request.getTopic().trim() + " - " + request.getChurchName().trim();
    }

    private String buildTextBody(PublicContactRequest request) {
        String phone = StringUtils.hasText(request.getPhone()) ? request.getPhone().trim() : "Not provided";
        String attachment = request.getDocument() != null && !request.getDocument().isEmpty()
                ? safeFileName(request.getDocument())
                : "None";

        String lineSeparator = System.lineSeparator();
        return String.join(
                lineSeparator,
                "New public contact request",
                "",
                "Topic: " + request.getTopic().trim(),
                "Full name: " + request.getFullName().trim(),
                "Email: " + request.getEmail().trim(),
                "Church name: " + request.getChurchName().trim(),
                "Phone: " + phone,
                "Text permission: " + (request.isTextPermission() ? "Yes" : "No"),
                "Attachment: " + attachment,
                "",
                "Request description:",
                request.getRequestDescription().trim()
        );
    }

    private String buildHtmlBody(PublicContactRequest request) {
        String attachment = request.getDocument() != null && !request.getDocument().isEmpty()
                ? safeFileName(request.getDocument())
                : "None";

        String description = escape(request.getRequestDescription())
                .replace("\r\n", "\n")
                .replace("\n", "<br/>");

        return "<html>\n"
                + "  <body>\n"
                + "    <h2>New public contact request</h2>\n"
                + "    <p><strong>Topic:</strong> " + escape(request.getTopic()) + "</p>\n"
                + "    <p><strong>Full name:</strong> " + escape(request.getFullName()) + "</p>\n"
                + "    <p><strong>Email:</strong> " + escape(request.getEmail()) + "</p>\n"
                + "    <p><strong>Church name:</strong> " + escape(request.getChurchName()) + "</p>\n"
                + "    <p><strong>Phone:</strong> "
                + escape(StringUtils.hasText(request.getPhone()) ? request.getPhone().trim() : "Not provided")
                + "</p>\n"
                + "    <p><strong>Text permission:</strong> " + (request.isTextPermission() ? "Yes" : "No") + "</p>\n"
                + "    <p><strong>Attachment:</strong> " + escape(attachment) + "</p>\n"
                + "    <h3>Request description</h3>\n"
                + "    <p>" + description + "</p>\n"
                + "  </body>\n"
                + "</html>\n";
    }

    private String escape(String value) {
        return HtmlUtils.htmlEscape(value == null ? "" : value.trim());
    }

    private String safeFileName(MultipartFile document) {
        String original = normalizedOriginalFilename(document);
        return StringUtils.hasText(original) ? original : "attachment";
    }

    private String extensionOf(String fileName) {
        if (!StringUtils.hasText(fileName) || !fileName.contains(".")) {
            return "";
        }
        return fileName.substring(fileName.lastIndexOf('.') + 1).trim().toLowerCase(Locale.ROOT);
    }

    private String normalizedOriginalFilename(MultipartFile document) {
        String original = document.getOriginalFilename();
        if (!StringUtils.hasText(original)) {
            return "";
        }

        String normalized = original.replace('\\', '/').trim();
        int lastSlash = normalized.lastIndexOf('/');
        return lastSlash >= 0 ? normalized.substring(lastSlash + 1).trim() : normalized;
    }

    private String normalizedContentType(MultipartFile document) {
        String contentType = document.getContentType();
        return StringUtils.hasText(contentType)
                ? contentType.trim().toLowerCase(Locale.ROOT)
                : "";
    }

    private boolean containsControlCharacters(String value) {
        return value.chars().anyMatch(Character::isISOControl);
    }
}
