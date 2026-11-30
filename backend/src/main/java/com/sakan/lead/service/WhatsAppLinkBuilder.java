package com.sakan.lead.service;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import org.springframework.stereotype.Component;

@Component
public class WhatsAppLinkBuilder {
    public String build(String e164Phone, String listingTitle) {
        if (e164Phone == null || !e164Phone.matches("\\+[1-9][0-9]{7,14}")) {
            throw new IllegalArgumentException("The listing contact does not have a valid E.164 phone number");
        }
        String phone = e164Phone.substring(1);
        String text = "Hello, I'm interested in your listing: " + listingTitle;
        return "https://wa.me/" + phone + "?text=" + URLEncoder.encode(text, StandardCharsets.UTF_8);
    }
}
