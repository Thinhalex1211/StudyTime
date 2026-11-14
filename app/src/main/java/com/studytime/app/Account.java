package com.studytime.app;

final class Account {
    final long id;
    final String name;
    final String email;
    final byte[] avatar;

    Account(long id, String name, String email, byte[] avatar) {
        this.id = id;
        this.name = name;
        this.email = email;
        this.avatar = avatar;
    }

    String initials() {
        String[] words = name.split("\\s+");
        if (words.length == 0 || words[0].isEmpty()) return "ST";
        String initials = firstLetter(words[0]);
        if (words.length > 1) {
            initials += firstLetter(words[words.length - 1]);
        }
        return initials.toUpperCase(java.util.Locale.ROOT);
    }

    private static String firstLetter(String word) {
        return word.substring(0, word.offsetByCodePoints(0, 1));
    }
}
