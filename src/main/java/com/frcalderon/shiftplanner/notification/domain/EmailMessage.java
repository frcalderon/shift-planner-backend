package com.frcalderon.shiftplanner.notification.domain;

public record EmailMessage(String to, String subject, String text, String html) {
}
