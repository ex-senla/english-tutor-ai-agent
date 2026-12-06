/**
 * Chatbot state machine domain.
 * Platform-agnostic.
 */
@org.springframework.modulith.ApplicationModule(
        allowedDependencies = {"teacher :: teacher",
                "student :: student",
                "student :: lesson",
                "dictionary :: dictionary",
                "dictionary :: word",
                "shared :: shared",
                "exercise :: exercise",
                "exercise :: interactive",
                "generator :: document",
                "support :: support",
                "audit :: audit"}
)
package com.hydroyura.eta.chatbot;
