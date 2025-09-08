package Tran;
import java.util.List;
import java.util.Optional;

public class TokenManager {
    private final List<Token> tokens;
    private int position = 0;

    public TokenManager(List<Token> tokens) {
        this.tokens = tokens;
    }

    public boolean done() {
        return position >= tokens.size();
    }

    public Optional<Token> matchAndRemove(Token.TokenTypes t) {
        if (done()) {
            return Optional.empty();
        }

        if (tokens.get(position).getType() == t) {
            return Optional.of(tokens.get(position++));
        }

        return Optional.empty();
    }

    public Optional<Token> peek(int i) {
        int peekPosition = position + i;
        if (peekPosition >= 0 && peekPosition < tokens.size()) {
            return Optional.of(tokens.get(peekPosition));
        }
        return Optional.empty();
    }

    public boolean nextTwoTokensMatch(Token.TokenTypes first, Token.TokenTypes second) {
        return peek(0).map(token -> token.getType() == first).orElse(false) &&
                peek(1).map(token -> token.getType() == second).orElse(false);
    }

    public boolean nextIsEither(Token.TokenTypes first, Token.TokenTypes second) {
        return peek(0).map(token -> token.getType() == first || token.getType() == second).orElse(false);
    }

    public int getCurrentLine() {
        return peek(0).map(Token::getLineNumber).orElse(-1);
    }

    public int getCurrentColumnNumber() {
        return peek(0).map(Token::getColumnNumber).orElse(-1);
    }

    // Added method to get the current position
    public int getPosition() {
        return position;
    }

    // Added method to set the position
    public void setPosition(int position) {
        if (position >= 0 && position <= tokens.size()) {
            this.position = position;
        }
    }
}