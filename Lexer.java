package Tran;

import java.util.*;

public class Lexer {
    private final TextManager textManager;
    private final List<Token> tokens;
    private final Map<String, Token.TokenTypes> keywords;
    private final Stack<Integer> indentationLevels;
    private int currentIndentLevel;
    private boolean forceIndentNextLine = false;

    public Lexer(String input) {
        this.textManager = new TextManager(input);
        this.tokens = new LinkedList<>();
        this.keywords = new HashMap<>();
        this.indentationLevels = new Stack<>();
        this.indentationLevels.push(0);
        this.currentIndentLevel = 0;

        // Tran language keywords
        keywords.put("implements", Token.TokenTypes.IMPLEMENTS);
        keywords.put("class", Token.TokenTypes.CLASS);
        keywords.put("interface", Token.TokenTypes.INTERFACE);
        keywords.put("loop", Token.TokenTypes.LOOP);
        keywords.put("if", Token.TokenTypes.IF);
        keywords.put("else", Token.TokenTypes.ELSE);
        keywords.put("new", Token.TokenTypes.NEW);
        keywords.put("private", Token.TokenTypes.PRIVATE);
        keywords.put("shared", Token.TokenTypes.SHARED);
        keywords.put("construct", Token.TokenTypes.CONSTRUCT);
    }

    public List<Token> Lex() throws SyntaxErrorException {
        while (!textManager.isAtEnd()) {
            // This Handles indentation at the beginning of a line
            if (tokens.size() > 0 && tokens.get(tokens.size() - 1).getType() == Token.TokenTypes.NEWLINE) {
                if (forceIndentNextLine) {
                    handleForcedIndentation();
                    forceIndentNextLine = false;
                } else {
                    handleIndentation();
                }
            }

            skipWhitespace();

            if (textManager.isAtEnd()) {
                break;
            }

            char c = textManager.peekCharacter();

            if (c == '{') {
                skipComment();

            } else if (Character.isLetter(c) || c == '_') {
                Token token = readWord();
                tokens.add(token);
                if (token.getType() == Token.TokenTypes.CLASS || token.getType() == Token.TokenTypes.INTERFACE) {
                    forceIndentNextLine = true;
                }
            } else if (Character.isDigit(c) || (c == '.' && Character.isDigit(peekNext()))) {
                tokens.add(readNumber());
            } else if (c == '"') {
                tokens.add(readString());
            } else if (c == '\n') {
                textManager.getCharacter(); // Consume newline
                tokens.add(new Token(Token.TokenTypes.NEWLINE, textManager.getLineNumber(), textManager.getColumnNumber()));
            } else if (isPunctuation(c) || isComparisonOperator(c)) {
                tokens.add(readPunctuation());
            } else {
                throw new SyntaxErrorException("Unexpected character: " + c, textManager.getLineNumber(), textManager.getColumnNumber());
            }
        }

        // This Adds any remaining DEDENT tokens at the end of file
        while (indentationLevels.size() > 1) {
            indentationLevels.pop();
            tokens.add(new Token(Token.TokenTypes.DEDENT, textManager.getLineNumber(), textManager.getColumnNumber()));
        }

        return tokens;
    }

    private void handleIndentation() throws SyntaxErrorException {
        int spaces = 0;

        // This loop count the spaces at the beginning of the line
        while (!textManager.isAtEnd() &&
                (textManager.peekCharacter() == ' ' || textManager.peekCharacter() == '\t')) {
            if (textManager.peekCharacter() == '\t') {
                spaces += 4; // Count tabs as 4 spaces
            } else {
                spaces += 1;
            }
            textManager.getCharacter();
        }

        if (textManager.isAtEnd() || textManager.peekCharacter() == '\n') {
            return;
        }

        //  This gets the current indentation level
        int currentLevel = indentationLevels.peek();

        if (spaces > currentLevel) {
            // Indentation increased
            indentationLevels.push(spaces);
            tokens.add(new Token(Token.TokenTypes.INDENT, textManager.getLineNumber(), textManager.getColumnNumber()));
        } else if (spaces < currentLevel) {
            // Indentation decreased
            while (!indentationLevels.isEmpty() && spaces < indentationLevels.peek()) {
                indentationLevels.pop();
                tokens.add(new Token(Token.TokenTypes.DEDENT, textManager.getLineNumber(), textManager.getColumnNumber()));
            }

            if (!indentationLevels.isEmpty() && spaces != indentationLevels.peek()) {
                indentationLevels.push(spaces);
            }
        }
    }

    private void handleForcedIndentation() {
        int currentLevel = indentationLevels.peek();
        int newLevel = currentLevel + 4; // Simulate a 4-space indent
        indentationLevels.push(newLevel);
        tokens.add(new Token(Token.TokenTypes.INDENT, textManager.getLineNumber(), textManager.getColumnNumber()));
    }

    private void skipComment() {
        textManager.getCharacter(); // Consume '{'

        while (!textManager.isAtEnd() && textManager.peekCharacter() != '}') {
            textManager.getCharacter();
        }

        if (!textManager.isAtEnd()) {
            textManager.getCharacter(); // Consume '}'
        }
    }

    private Token readWord() {
        StringBuilder buffer = new StringBuilder();
        int line = textManager.getLineNumber();
        int column = textManager.getColumnNumber();

        while (!textManager.isAtEnd() &&
                (Character.isLetterOrDigit(textManager.peekCharacter()) ||
                        textManager.peekCharacter() == '_')) {
            buffer.append(textManager.getCharacter());
        }

        String word = buffer.toString();

        if (keywords.containsKey(word)) {
            return new Token(keywords.get(word), line, column);
        } else {
            return new Token(Token.TokenTypes.WORD, line, column, word);
        }
    }

    private Token readNumber() {
        StringBuilder buffer = new StringBuilder();
        int line = textManager.getLineNumber();
        int column = textManager.getColumnNumber();

        if (textManager.peekCharacter() == '.') {
            buffer.append(textManager.getCharacter());

            if (!Character.isDigit(textManager.peekCharacter())) {
                return new Token(Token.TokenTypes.DOT, line, column);
            }
        }

        while (!textManager.isAtEnd() && Character.isDigit(textManager.peekCharacter())) {
            buffer.append(textManager.getCharacter());
        }

        if (!textManager.isAtEnd() && textManager.peekCharacter() == '.') {
            buffer.append(textManager.getCharacter());

            while (!textManager.isAtEnd() && Character.isDigit(textManager.peekCharacter())) {
                buffer.append(textManager.getCharacter());
            }
        }

        return new Token(Token.TokenTypes.NUMBER, line, column, buffer.toString());
    }

    private Token readString() throws SyntaxErrorException {
        StringBuilder buffer = new StringBuilder();
        int line = textManager.getLineNumber();
        int column = textManager.getColumnNumber();

        textManager.getCharacter();

        while (!textManager.isAtEnd() && textManager.peekCharacter() != '"') {
            buffer.append(textManager.getCharacter());
        }

        if (textManager.isAtEnd()) {
            throw new SyntaxErrorException("Unterminated string", line, column);
        }

        textManager.getCharacter();

        return new Token(Token.TokenTypes.QUOTEDSTRING, line, column, buffer.toString());
    }

    private boolean isPunctuation(char c) {
        return c == '=' || c == '+' || c == '-' || c == '*' || c == '/' ||
                c == '(' || c == ')' || c == ',' || c == '.' || c == ':' ||
                c == '<' || c == '>' || c == '!';
    }

    private boolean isComparisonOperator(char c) {
        return c == '=' || c == '<' || c == '>' || c == '!';
    }

    private Token readPunctuation() throws SyntaxErrorException {
        int line = textManager.getLineNumber();
        int column = textManager.getColumnNumber();
        char c = textManager.getCharacter();

        switch (c) {
            case '=':
                if (!textManager.isAtEnd() && textManager.peekCharacter() == '=') {
                    textManager.getCharacter();
                    return new Token(Token.TokenTypes.EQUAL, line, column);
                }
                return new Token(Token.TokenTypes.ASSIGN, line, column);
            case '+':
                if (!textManager.isAtEnd() && textManager.peekCharacter() == '+') {
                    textManager.getCharacter();
                }
                return new Token(Token.TokenTypes.PLUS, line, column);
            case '-':
                if (!textManager.isAtEnd() && textManager.peekCharacter() == '-') {
                    textManager.getCharacter();
                }
                return new Token(Token.TokenTypes.MINUS, line, column);
            case '*': return new Token(Token.TokenTypes.TIMES, line, column);
            case '/': return new Token(Token.TokenTypes.DIVIDE, line, column);
            case '(': return new Token(Token.TokenTypes.LPAREN, line, column);
            case ')': return new Token(Token.TokenTypes.RPAREN, line, column);
            case ',': return new Token(Token.TokenTypes.COMMA, line, column);
            case '.': return new Token(Token.TokenTypes.DOT, line, column);
            case ':': return new Token(Token.TokenTypes.COLON, line, column);
            case '>':
                if (!textManager.isAtEnd() && textManager.peekCharacter() == '=') {
                    textManager.getCharacter();
                    return new Token(Token.TokenTypes.GREATERTHANEQUAL, line, column);
                }
                return new Token(Token.TokenTypes.GREATERTHAN, line, column);
            case '<':
                if (!textManager.isAtEnd() && textManager.peekCharacter() == '=') {
                    textManager.getCharacter();
                    return new Token(Token.TokenTypes.LESSTHANEQUAL, line, column);
                }
                return new Token(Token.TokenTypes.LESSTHAN, line, column);
            case '!':
                if (!textManager.isAtEnd() && textManager.peekCharacter() == '=') {
                    textManager.getCharacter();
                    return new Token(Token.TokenTypes.NOTEQUAL, line, column);
                }
                throw new SyntaxErrorException("Expected '=' after '!'", line, column);
            default:
                throw new SyntaxErrorException("Unexpected character: " + c, line, column);
        }
    }

    private void skipWhitespace() {
        while (!textManager.isAtEnd() && Character.isWhitespace(textManager.peekCharacter()) && textManager.peekCharacter() != '\n') {
            textManager.getCharacter();
        }
    }

    private char peekNext() {
        if (textManager.isAtEnd()) {
            return '\0';
        }

        int position = textManager.getPosition();
        textManager.getCharacter();
        char next = textManager.peekCharacter();
        textManager.setPosition(position);

        return next;
    }
}
