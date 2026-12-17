package org.ungoogled.samsungkeyboard;

/** Bounded, short-lived word and context. Cursor positions are UTF-16 offsets, as in InputConnection. */
final class WordWindow {
    final int cursor;
    final String prefix, context, completed;
    final boolean atEnd;

    private WordWindow(int position, String prefix, String context, String completed, boolean atEnd) {
        this.cursor = position;
        this.prefix = prefix;
        this.context = context;
        this.completed = completed;
        this.atEnd = atEnd;
    }

    static WordWindow read(CharSequence surrounding, int start, int end, int offset) {
        if (surrounding == null || start != end || start < 0 || start > surrounding.length()) return null;
        if (start < surrounding.length() && !Character.isWhitespace(surrounding.charAt(start))) return null;
        int from = Math.max(0, start - 96);
        String text = surrounding.subSequence(from, start).toString();
        int last = text.length();
        String prefix = CompletionWords.prefix(text, last, last);
        boolean space = text.endsWith(" ");
        String completed = space ? CompletionWords.prefix(text.substring(0, last - 1), last - 1, last - 1) : "";
        String context = (space || !prefix.isEmpty())
                ? CompletionWords.context(text.substring(0, last - prefix.length())) : "";
        int position = offset < 0 || offset > Integer.MAX_VALUE - start ? -1 : offset + start;
        return new WordWindow(position, prefix, context, completed, start == surrounding.length());
    }

    boolean matches(WordWindow other) {
        return other != null && cursor == other.cursor && atEnd == other.atEnd && prefix.equals(other.prefix)
                && context.equals(other.context) && completed.equals(other.completed);
    }

    // Require a previously observed word and exactly one new space, not a cursor jump or a paste.
    boolean canCorrect(WordWindow previous, int oldStart, int oldEnd, int newStart) {
        return previous != null && previous.atEnd && atEnd && !completed.isEmpty() && cursor >= 0
                && previous.cursor == oldStart && oldStart == oldEnd && newStart == cursor
                && cursor == oldStart + 1 && completed.equals(previous.prefix);
    }
}
