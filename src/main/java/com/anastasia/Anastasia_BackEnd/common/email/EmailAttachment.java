package com.anastasia.Anastasia_BackEnd.common.email;

public record EmailAttachment(
        String fileName,
        String contentType,
        byte[] content
) {
}
