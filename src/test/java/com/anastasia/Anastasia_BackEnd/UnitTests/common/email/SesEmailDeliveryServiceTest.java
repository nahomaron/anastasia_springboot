package com.anastasia.Anastasia_BackEnd.UnitTests.common.email;

import com.anastasia.Anastasia_BackEnd.UnitTests.support.LenientMockitoTest;
import com.anastasia.Anastasia_BackEnd.common.email.EmailAttachment;
import com.anastasia.Anastasia_BackEnd.common.email.OutboundEmail;
import com.anastasia.Anastasia_BackEnd.common.email.SesEmailDeliveryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import software.amazon.awssdk.services.sesv2.SesV2Client;
import software.amazon.awssdk.services.sesv2.model.SendEmailRequest;
import software.amazon.awssdk.services.sesv2.model.SendEmailResponse;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@LenientMockitoTest
class SesEmailDeliveryServiceTest {

    @Mock
    private SesV2Client sesClient;

    private SesEmailDeliveryService service;

    @BeforeEach
    void setUp() {
        service = new SesEmailDeliveryService(sesClient, true, "allowed@example.com");
        when(sesClient.sendEmail(any(SendEmailRequest.class)))
                .thenReturn(SendEmailResponse.builder().messageId("message-1").build());
    }

    @Test
    void sendsRawMimeThroughSesV2WithAttachmentAndReplyTo() {
        service.send(OutboundEmail.builder()
                .fromName("Anastasis")
                .fromAddress("noreply@anastasisapp.com")
                .to("allowed@example.com")
                .replyTo("person@example.com")
                .subject("Contact request")
                .textBody("Plain text")
                .htmlBody("<p>HTML</p>")
                .attachments(List.of(new EmailAttachment(
                        "request.pdf",
                        "application/pdf",
                        "pdf-content".getBytes(StandardCharsets.UTF_8)
                )))
                .build());

        ArgumentCaptor<SendEmailRequest> request = ArgumentCaptor.forClass(SendEmailRequest.class);
        verify(sesClient).sendEmail(request.capture());

        String rawMessage = request.getValue().content().raw().data().asUtf8String();
        assertThat(rawMessage).contains("Contact request");
        assertThat(rawMessage).contains("person@example.com");
        assertThat(rawMessage).contains("request.pdf");
        assertThat(rawMessage).contains("multipart/mixed");
    }

    @Test
    void rejectsRecipientOutsideConfiguredAllowlist() {
        assertThatThrownBy(() -> service.send(OutboundEmail.builder()
                .fromName("Anastasis")
                .fromAddress("noreply@anastasisapp.com")
                .to("other@example.com")
                .subject("Blocked")
                .textBody("No")
                .build()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("allowlist");

        verify(sesClient, never()).sendEmail(any(SendEmailRequest.class));
    }
}
