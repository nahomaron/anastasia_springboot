package com.anastasia.Anastasia_BackEnd.common.email;

import lombok.Builder;

import java.util.List;

@Builder
public record OutboundEmail(
        String fromName,
        String fromAddress,
        String to,
        String replyTo,
        String subject,
        String textBody,
        String htmlBody,
        List<EmailAttachment> attachments
) {
    public OutboundEmail {
        attachments = attachments == null ? List.of() : List.copyOf(attachments);
    }
}
