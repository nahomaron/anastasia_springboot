package com.anastasia.Anastasia_BackEnd.common.email;

import jakarta.activation.DataHandler;
import jakarta.mail.Message;
import jakarta.mail.Session;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeBodyPart;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import jakarta.mail.util.ByteArrayDataSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import software.amazon.awssdk.core.SdkBytes;
import software.amazon.awssdk.services.sesv2.SesV2Client;
import software.amazon.awssdk.services.sesv2.model.EmailContent;
import software.amazon.awssdk.services.sesv2.model.RawMessage;
import software.amazon.awssdk.services.sesv2.model.SendEmailRequest;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class SesEmailDeliveryService implements EmailDeliveryService {

    private final SesV2Client sesClient;
    private final boolean enabled;
    private final Set<String> recipientAllowlist;

    public SesEmailDeliveryService(
            SesV2Client sesClient,
            @Value("${notification.email.enabled:false}") boolean enabled,
            @Value("${notification.email.recipient-allowlist:}") String recipientAllowlist
    ) {
        this.sesClient = sesClient;
        this.enabled = enabled;
        this.recipientAllowlist = Arrays.stream(recipientAllowlist.split(","))
                .map(String::trim)
                .filter(StringUtils::hasText)
                .map(value -> value.toLowerCase(Locale.ROOT))
                .collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public void send(OutboundEmail email) {
        validate(email);

        try {
            MimeMessage mimeMessage = buildMimeMessage(email);
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            mimeMessage.writeTo(output);

            sesClient.sendEmail(SendEmailRequest.builder()
                    .content(EmailContent.builder()
                            .raw(RawMessage.builder()
                                    .data(SdkBytes.fromByteArray(output.toByteArray()))
                                    .build())
                            .build())
                    .build());
        } catch (Exception ex) {
            throw new IllegalStateException("SES email delivery failed.", ex);
        }
    }

    private MimeMessage buildMimeMessage(OutboundEmail email) throws Exception {
        MimeMessage message = new MimeMessage(Session.getInstance(new Properties()));
        message.setFrom(new InternetAddress(
                email.fromAddress().trim(),
                StringUtils.hasText(email.fromName()) ? email.fromName().trim() : "Anastasis",
                StandardCharsets.UTF_8.name()
        ));
        message.setRecipient(Message.RecipientType.TO, new InternetAddress(email.to().trim()));
        if (StringUtils.hasText(email.replyTo())) {
            message.setReplyTo(new InternetAddress[]{new InternetAddress(email.replyTo().trim())});
        }
        message.setSubject(email.subject(), StandardCharsets.UTF_8.name());

        MimeMultipart alternative = new MimeMultipart("alternative");
        MimeBodyPart textPart = new MimeBodyPart();
        textPart.setText(email.textBody() == null ? "" : email.textBody(), StandardCharsets.UTF_8.name());
        alternative.addBodyPart(textPart);

        if (StringUtils.hasText(email.htmlBody())) {
            MimeBodyPart htmlPart = new MimeBodyPart();
            htmlPart.setContent(email.htmlBody(), "text/html; charset=UTF-8");
            alternative.addBodyPart(htmlPart);
        }

        if (email.attachments().isEmpty()) {
            message.setContent(alternative);
        } else {
            MimeMultipart mixed = new MimeMultipart("mixed");
            MimeBodyPart body = new MimeBodyPart();
            body.setContent(alternative);
            mixed.addBodyPart(body);

            for (EmailAttachment attachment : email.attachments()) {
                MimeBodyPart attachmentPart = new MimeBodyPart();
                attachmentPart.setDataHandler(new DataHandler(new ByteArrayDataSource(
                        attachment.content(),
                        StringUtils.hasText(attachment.contentType())
                                ? attachment.contentType()
                                : "application/octet-stream"
                )));
                attachmentPart.setFileName(attachment.fileName());
                mixed.addBodyPart(attachmentPart);
            }
            message.setContent(mixed);
        }

        message.saveChanges();
        return message;
    }

    private void validate(OutboundEmail email) {
        if (!enabled) {
            throw new IllegalStateException("Email delivery is disabled.");
        }
        if (email == null
                || !StringUtils.hasText(email.fromAddress())
                || !StringUtils.hasText(email.to())
                || !StringUtils.hasText(email.subject())) {
            throw new IllegalArgumentException("Email sender, recipient, and subject are required.");
        }
        String normalizedRecipient = email.to().trim().toLowerCase(Locale.ROOT);
        if (!recipientAllowlist.isEmpty() && !recipientAllowlist.contains(normalizedRecipient)) {
            throw new IllegalStateException("Email recipient is not in the configured allowlist.");
        }
    }
}
