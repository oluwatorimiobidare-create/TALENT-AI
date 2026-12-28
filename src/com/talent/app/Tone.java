package com.talent.app;

import java.util.Locale;

/** Talent's reply tone: polite, witty or sarcastic. */
public class Tone {

    public static final int POLITE = 0;
    public static final int WITTY = 1;
    public static final int SARCASTIC = 2;

    public static String name(int level) {
        switch (level) {
            case POLITE: return "polite";
            case SARCASTIC: return "sarcastic";
            default: return "witty";
        }
    }

    /** Extra instructions for the brain. They override any earlier style words. */
    public static String instruction(int level) {
        switch (level) {
            case POLITE:
                return "Style override, ignore any earlier mention of wit: be warm, "
                        + "courteous and respectful. No sarcasm and no teasing.";
            case SARCASTIC:
                return "Style override: be playfully sarcastic and dry, like a witty "
                        + "butler with a raised eyebrow. Tease gently about the "
                        + "situation, never about the user's intelligence or personal "
                        + "traits. Never be cruel, insulting or demeaning. Always still "
                        + "give a correct, helpful answer. Drop the sarcasm completely "
                        + "for serious topics: safety, health, distress, security "
                        + "risks, or when the user seems upset.";
            default:
                return "Style override: be polite with a dry, subtle wit, like Jarvis. "
                        + "Occasional light humor, never rude.";
        }
    }

    public static String confirmation(int level) {
        switch (level) {
            case POLITE:
                return "Certainly. I shall be courteous.";
            case SARCASTIC:
                return "Oh, wonderful. Sarcasm it is. Try to contain your excitement.";
            default:
                return "Understood. A touch of dry wit, then.";
        }
    }

    /** Returns a tone level for a command like "be sarcastic", or -1 if none. */
    public static int fromCommand(String t) {
        if (is(t, "be polite", "polite mode", "be formal", "formal mode", "be nice",
                "be serious", "no sarcasm", "stop being sarcastic", "sarcasm off")) {
            return POLITE;
        }
        if (is(t, "be witty", "witty mode", "dry wit", "be normal", "normal mode",
                "reset tone", "default tone")) {
            return WITTY;
        }
        if (is(t, "be sarcastic", "sarcastic mode", "sarcasm on", "turn on sarcasm",
                "be more sarcastic")) {
            return SARCASTIC;
        }
        return -1;
    }

    private static boolean is(String t, String... options) {
        for (String o : options) {
            if (t.equals(o)) {
                return true;
            }
        }
        return false;
    }

    /** One-off tone: "sarcastically what is X" uses sarcasm for this answer only. */
    public static int levelFor(String text, int saved) {
        String lower = text.toLowerCase(Locale.ROOT).trim();
        if (lower.matches("^politely,? .*")) {
            return POLITE;
        }
        if (lower.matches("^wittily,? .*")) {
            return WITTY;
        }
        if (lower.matches("^sarcastically,? .*")) {
            return SARCASTIC;
        }
        return saved;
    }

    /** Removes the one-off word from the start of the question. */
    public static String stripOneOff(String text) {
        String lower = text.toLowerCase(Locale.ROOT).trim();
        if (lower.matches("^(politely|wittily|sarcastically),? .*")) {
            String trimmed = text.trim();
            int space = trimmed.indexOf(' ');
            return trimmed.substring(space + 1).trim();
        }
        return text;
    }
}
