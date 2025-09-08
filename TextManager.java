package Tran;

public class TextManager {
    private final String input;
    private int position;
    private int lineNumber;
    private int columnNumber;

    public TextManager(String input) {
        this.input = input;
        this.position = 0;
        this.lineNumber = 1;
        this.columnNumber = 1;
    }

    public boolean isAtEnd() {
        return position >= input.length();
    }

    public char peekCharacter() {
        if (isAtEnd()) {
            return '\0';
        }
        return input.charAt(position);
    }

    public char getCharacter() {
        if (isAtEnd()) {
            return '\0';
        }
        char c = input.charAt(position++);

        if (c == '\n') {
            lineNumber++;
            columnNumber = 1;
        } else {
            columnNumber++;
        }
        return c;
    }

    public int getLineNumber() {
        return lineNumber;
    }

    public int getColumnNumber() {
        return columnNumber;
    }

    public int getPosition() {
        return position;
    }

    public void setPosition(int position) {
        this.position = position;
    }
}