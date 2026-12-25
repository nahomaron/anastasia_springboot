package com.anastasia.Anastasia_BackEnd.core.notification.template;

import lombok.Getter;

@Getter
public enum EmailTemplateName {

    ACTIVATE_ACCOUNT("activate_account"),
    RESET_PASSWORD("reset_password"),
    WELCOME("welcome"),
    NOTIFICATION("notification"),
    CHURCH_INVITATION("church_invitation"),
    PAYMENT_RECEIPT("payment_receipt"),
    SUBSCRIPTION_ACTIVATED("subscription_activated"),
    SUBSCRIPTION_CANCELED("subscription_canceled");

    private final String name;

    EmailTemplateName(String name) {
        this.name = name;
    }
}
