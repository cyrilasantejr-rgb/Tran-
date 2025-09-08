package Tran;
import AST.*;

import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;
import java.util.Optional;

public class Parser {
    private final TranNode tranNode;
    private final TokenManager tokenManager;

    public Parser(TranNode top, List<Token> tokens) {
        this.tranNode = top;
        this.tokenManager = new TokenManager(tokens);
    }

    // Tran = { Class | Interface }
    public void Tran() throws SyntaxErrorException {
        while (!tokenManager.done()) {
            if (tokenManager.matchAndRemove(Token.TokenTypes.INTERFACE).isPresent()) {
                parseInterface();
            } else if (tokenManager.matchAndRemove(Token.TokenTypes.CLASS).isPresent()) {
                parseClass();
            } else if (!tokenManager.done()) {
                // Skip unexpected tokens
                tokenManager.matchAndRemove(tokenManager.peek(0).get().getType());
            }
        }
    }

    // Interface = "interface" Word Newline Indent {MethodHeader} Dedent
    private void parseInterface() throws SyntaxErrorException {
        InterfaceNode interfaceNode = new InterfaceNode();

        // Get interface name
        Optional<Token> nameToken = tokenManager.matchAndRemove(Token.TokenTypes.WORD);
        if (nameToken.isEmpty()) {
            throw new SyntaxErrorException("Expected interface name", tokenManager.getCurrentLine(), tokenManager.getCurrentColumnNumber());
        }
        interfaceNode.name = nameToken.get().getValue();

        // Expect newline after interface name
        if (tokenManager.matchAndRemove(Token.TokenTypes.NEWLINE).isEmpty()) {
            throw new SyntaxErrorException("Expected newline after interface declaration", tokenManager.getCurrentLine(), tokenManager.getCurrentColumnNumber());
        }

        // Expect indent for interface body
        if (tokenManager.matchAndRemove(Token.TokenTypes.INDENT).isEmpty()) {
            throw new SyntaxErrorException("Expected indentation for interface body", tokenManager.getCurrentLine(), tokenManager.getCurrentColumnNumber());
        }

        // Parse method headers
        while (!tokenManager.done() &&
                tokenManager.peek(0).isPresent() &&
                tokenManager.peek(0).get().getType() == Token.TokenTypes.WORD) {

            MethodHeaderNode methodHeader = parseMethodHeader();
            interfaceNode.methods.add(methodHeader);

            // Try to consume a newline after method header if present
            tokenManager.matchAndRemove(Token.TokenTypes.NEWLINE);
        }

        // Consume additional newlines
        while (!tokenManager.done() && tokenManager.peek(0).isPresent() &&
                tokenManager.peek(0).get().getType() == Token.TokenTypes.NEWLINE) {
            tokenManager.matchAndRemove(Token.TokenTypes.NEWLINE);
        }

        // Expect dedent after interface body
        if (!tokenManager.done() && tokenManager.peek(0).isPresent() &&
                tokenManager.peek(0).get().getType() == Token.TokenTypes.DEDENT) {
            tokenManager.matchAndRemove(Token.TokenTypes.DEDENT);
        }

        tranNode.Interfaces.add(interfaceNode);
    }

    // MethodHeader = Word "(" [Parameters] ")" [":" ReturnTypes]
    private MethodHeaderNode parseMethodHeader() throws SyntaxErrorException {
        MethodHeaderNode methodHeader = new MethodHeaderNode();

        // Get method name
        Optional<Token> nameToken = tokenManager.matchAndRemove(Token.TokenTypes.WORD);
        if (nameToken.isEmpty()) {
            throw new SyntaxErrorException("Expected method name", tokenManager.getCurrentLine(), tokenManager.getCurrentColumnNumber());
        }
        methodHeader.name = nameToken.get().getValue();

        // Parse parameters
        if (tokenManager.matchAndRemove(Token.TokenTypes.LPAREN).isEmpty()) {
            throw new SyntaxErrorException("Expected '(' after method name", tokenManager.getCurrentLine(), tokenManager.getCurrentColumnNumber());
        }

        // Parse parameters if present
        if (tokenManager.peek(0).isPresent() && tokenManager.peek(0).get().getType() == Token.TokenTypes.WORD) {
            parseParameterList(methodHeader);
        }

        // Expect closing parenthesis
        if (tokenManager.matchAndRemove(Token.TokenTypes.RPAREN).isEmpty()) {
            throw new SyntaxErrorException("Expected ')' after parameters", tokenManager.getCurrentLine(), tokenManager.getCurrentColumnNumber());
        }

        // Parse return values if present
        if (tokenManager.matchAndRemove(Token.TokenTypes.COLON).isPresent()) {
            parseReturnList(methodHeader);
        }

        return methodHeader;
    }

    private void parseParameterList(MethodHeaderNode methodHeader) throws SyntaxErrorException {
        do {
            VariableDeclarationNode param = new VariableDeclarationNode();

            // Parse parameter type
            Optional<Token> typeToken = tokenManager.matchAndRemove(Token.TokenTypes.WORD);
            if (typeToken.isEmpty()) {
                throw new SyntaxErrorException("Expected parameter type", tokenManager.getCurrentLine(), tokenManager.getCurrentColumnNumber());
            }
            param.type = typeToken.get().getValue();

            // Parse parameter name
            Optional<Token> nameToken = tokenManager.matchAndRemove(Token.TokenTypes.WORD);
            if (nameToken.isEmpty()) {
                throw new SyntaxErrorException("Expected parameter name", tokenManager.getCurrentLine(), tokenManager.getCurrentColumnNumber());
            }
            param.name = nameToken.get().getValue();

            methodHeader.parameters.add(param);

        } while (tokenManager.matchAndRemove(Token.TokenTypes.COMMA).isPresent());
    }

    private void parseReturnList(MethodHeaderNode methodHeader) throws SyntaxErrorException {
        do {
            VariableDeclarationNode returnVar = new VariableDeclarationNode();

            // Parse return type
            Optional<Token> typeToken = tokenManager.matchAndRemove(Token.TokenTypes.WORD);
            if (typeToken.isEmpty()) {
                throw new SyntaxErrorException("Expected return type", tokenManager.getCurrentLine(), tokenManager.getCurrentColumnNumber());
            }
            returnVar.type = typeToken.get().getValue();

            // Parse return name
            Optional<Token> nameToken = tokenManager.matchAndRemove(Token.TokenTypes.WORD);
            if (nameToken.isEmpty()) {
                throw new SyntaxErrorException("Expected return name", tokenManager.getCurrentLine(), tokenManager.getCurrentColumnNumber());
            }
            returnVar.name = nameToken.get().getValue();

            methodHeader.returns.add(returnVar);

        } while (tokenManager.matchAndRemove(Token.TokenTypes.COMMA).isPresent());
    }

    // Class = "class" Word ["implements" Word {"," Word}] Newline Indent {Member | Constructor | MethodDeclaration} Dedent
    private void parseClass() throws SyntaxErrorException {
        ClassNode classNode = new ClassNode();

        // Get class name
        Optional<Token> nameToken = tokenManager.matchAndRemove(Token.TokenTypes.WORD);
        if (nameToken.isEmpty()) {
            throw new SyntaxErrorException("Expected class name", tokenManager.getCurrentLine(), tokenManager.getCurrentColumnNumber());
        }
        classNode.name = nameToken.get().getValue();

        // Check for implements
        if (tokenManager.matchAndRemove(Token.TokenTypes.IMPLEMENTS).isPresent()) {
            // Get first interface name
            Optional<Token> interfaceToken = tokenManager.matchAndRemove(Token.TokenTypes.WORD);
            if (interfaceToken.isEmpty()) {
                throw new SyntaxErrorException("Expected interface name after 'implements'",
                        tokenManager.getCurrentLine(), tokenManager.getCurrentColumnNumber());
            }
            classNode.interfaces.add(interfaceToken.get().getValue());

            // Get additional interface names
            while (tokenManager.matchAndRemove(Token.TokenTypes.COMMA).isPresent()) {
                Optional<Token> additionalInterface = tokenManager.matchAndRemove(Token.TokenTypes.WORD);
                if (additionalInterface.isEmpty()) {
                    throw new SyntaxErrorException("Expected interface name after ','",
                            tokenManager.getCurrentLine(), tokenManager.getCurrentColumnNumber());
                }
                classNode.interfaces.add(additionalInterface.get().getValue());
            }
        }

        // Expect newline after class declaration
        if (tokenManager.matchAndRemove(Token.TokenTypes.NEWLINE).isEmpty()) {
            throw new SyntaxErrorException("Expected newline after class declaration",
                    tokenManager.getCurrentLine(), tokenManager.getCurrentColumnNumber());
        }

        // Expect indent for class body
        if (tokenManager.matchAndRemove(Token.TokenTypes.INDENT).isEmpty()) {
            throw new SyntaxErrorException("Expected indentation for class body",
                    tokenManager.getCurrentLine(), tokenManager.getCurrentColumnNumber());
        }

        // Parse class members, constructors, and methods
        while (!tokenManager.done() && tokenManager.peek(0).isPresent() &&
                tokenManager.peek(0).get().getType() != Token.TokenTypes.DEDENT) {

            if (tokenManager.peek(0).isPresent()) {
                Token.TokenTypes nextType = tokenManager.peek(0).get().getType();

                if (nextType == Token.TokenTypes.CONSTRUCT) {
                    // Constructor
                    classNode.constructors.add(parseConstructor());
                } else if (nextType == Token.TokenTypes.PRIVATE || nextType == Token.TokenTypes.SHARED) {
                    // Method with modifier
                    classNode.methods.add(parseMethodDeclaration());
                } else if (nextType == Token.TokenTypes.WORD) {
                    // Check if this is a method declaration or member
                    if (tokenManager.peek(1).isPresent() &&
                            tokenManager.peek(1).get().getType() == Token.TokenTypes.LPAREN) {
                        // Method declaration
                        classNode.methods.add(parseMethodDeclaration());
                    } else {
                        // Member variable
                        classNode.members.add(parseMember());
                    }
                } else {
                    // Skip unexpected tokens
                    tokenManager.matchAndRemove(nextType);
                }
            }
        }

        // Expect dedent after class body
        if (!tokenManager.done() && tokenManager.peek(0).isPresent() &&
                tokenManager.peek(0).get().getType() == Token.TokenTypes.DEDENT) {
            tokenManager.matchAndRemove(Token.TokenTypes.DEDENT);
        }

        tranNode.Classes.add(classNode);
    }

    // Constructor = "construct" "(" [Parameters] ")" Newline Indent [Statements] Dedent
    private ConstructorNode parseConstructor() throws SyntaxErrorException {
        ConstructorNode constructorNode = new ConstructorNode();

        // Match 'construct' keyword
        tokenManager.matchAndRemove(Token.TokenTypes.CONSTRUCT);

        // Parse parameters
        if (tokenManager.matchAndRemove(Token.TokenTypes.LPAREN).isEmpty()) {
            throw new SyntaxErrorException("Expected '(' after 'construct'",
                    tokenManager.getCurrentLine(), tokenManager.getCurrentColumnNumber());
        }

        // Parse parameters if present
        if (tokenManager.peek(0).isPresent() && tokenManager.peek(0).get().getType() == Token.TokenTypes.WORD) {
            constructorNode.parameters = parseParametersForMethod();
        }

        // Expect closing parenthesis
        if (tokenManager.matchAndRemove(Token.TokenTypes.RPAREN).isEmpty()) {
            throw new SyntaxErrorException("Expected ')' after constructor parameters",
                    tokenManager.getCurrentLine(), tokenManager.getCurrentColumnNumber());
        }

        // Expect newline
        if (tokenManager.matchAndRemove(Token.TokenTypes.NEWLINE).isEmpty()) {
            throw new SyntaxErrorException("Expected newline after constructor declaration",
                    tokenManager.getCurrentLine(), tokenManager.getCurrentColumnNumber());
        }

        // Check for indent (optional block with statements)
        if (tokenManager.matchAndRemove(Token.TokenTypes.INDENT).isPresent()) {
            // Parse statements
            constructorNode.statements = parseStatements();

            // Expect dedent
            if (tokenManager.matchAndRemove(Token.TokenTypes.DEDENT).isEmpty()) {
                throw new SyntaxErrorException("Expected dedent after constructor body",
                        tokenManager.getCurrentLine(), tokenManager.getCurrentColumnNumber());
            }
        }

        return constructorNode;
    }

    // Member = Type Word Newline
    private MemberNode parseMember() throws SyntaxErrorException {
        MemberNode memberNode = new MemberNode();
        VariableDeclarationNode declaration = new VariableDeclarationNode();

        // Get member type
        Optional<Token> typeToken = tokenManager.matchAndRemove(Token.TokenTypes.WORD);
        if (typeToken.isEmpty()) {
            throw new SyntaxErrorException("Expected member type",
                    tokenManager.getCurrentLine(), tokenManager.getCurrentColumnNumber());
        }
        declaration.type = typeToken.get().getValue();

        // Get member name
        Optional<Token> nameToken = tokenManager.matchAndRemove(Token.TokenTypes.WORD);
        if (nameToken.isEmpty()) {
            throw new SyntaxErrorException("Expected member name",
                    tokenManager.getCurrentLine(), tokenManager.getCurrentColumnNumber());
        }
        declaration.name = nameToken.get().getValue();

        // Try to match newline but don't require it
        tokenManager.matchAndRemove(Token.TokenTypes.NEWLINE);

        memberNode.declaration = declaration;
        return memberNode;
    }

    // MethodDeclaration = [private | shared] Word "(" [Parameters] ")" [":" ReturnTypes] Newline Indent [Statements] Dedent
    private MethodDeclarationNode parseMethodDeclaration() throws SyntaxErrorException {
        MethodDeclarationNode methodNode = new MethodDeclarationNode();

        // Check for private or shared modifiers - can have both
        if (tokenManager.matchAndRemove(Token.TokenTypes.PRIVATE).isPresent()) {
            methodNode.isPrivate = true;
        }

        if (tokenManager.matchAndRemove(Token.TokenTypes.SHARED).isPresent()) {
            methodNode.isShared = true;
        }

        // Get method name
        Optional<Token> nameToken = tokenManager.matchAndRemove(Token.TokenTypes.WORD);
        if (nameToken.isEmpty()) {
            throw new SyntaxErrorException("Expected method name",
                    tokenManager.getCurrentLine(), tokenManager.getCurrentColumnNumber());
        }
        methodNode.name = nameToken.get().getValue();

        // Parse parameters
        if (tokenManager.matchAndRemove(Token.TokenTypes.LPAREN).isEmpty()) {
            throw new SyntaxErrorException("Expected '(' after method name",
                    tokenManager.getCurrentLine(), tokenManager.getCurrentColumnNumber());
        }

        // Parse parameters if present
        if (tokenManager.peek(0).isPresent() && tokenManager.peek(0).get().getType() == Token.TokenTypes.WORD) {
            methodNode.parameters = parseParametersForMethod();
        }

        // Expect closing parenthesis
        if (tokenManager.matchAndRemove(Token.TokenTypes.RPAREN).isEmpty()) {
            throw new SyntaxErrorException("Expected ')' after method parameters",
                    tokenManager.getCurrentLine(), tokenManager.getCurrentColumnNumber());
        }

        // Parse return values if present
        if (tokenManager.matchAndRemove(Token.TokenTypes.COLON).isPresent()) {
            methodNode.returns = parseReturnsForMethod();
        }

        // Expect newline after method declaration
        if (tokenManager.matchAndRemove(Token.TokenTypes.NEWLINE).isEmpty()) {
            throw new SyntaxErrorException("Expected newline after method declaration",
                    tokenManager.getCurrentLine(), tokenManager.getCurrentColumnNumber());
        }

        // Check for indent (method body)
        if (tokenManager.matchAndRemove(Token.TokenTypes.INDENT).isPresent()) {
            // Parse local variables
            while (!tokenManager.done() && tokenManager.peek(0).isPresent() &&
                    tokenManager.peek(0).get().getType() == Token.TokenTypes.WORD &&
                    tokenManager.peek(1).isPresent() &&
                    tokenManager.peek(1).get().getType() == Token.TokenTypes.WORD) {

                VariableDeclarationNode localVar = new VariableDeclarationNode();

                // Get variable type
                Optional<Token> typeToken = tokenManager.matchAndRemove(Token.TokenTypes.WORD);
                localVar.type = typeToken.get().getValue();

                // Get variable name
                Optional<Token> varNameToken = tokenManager.matchAndRemove(Token.TokenTypes.WORD);
                localVar.name = varNameToken.get().getValue();

                // Check for initialization
                if (tokenManager.peek(0).isPresent() &&
                        tokenManager.peek(0).get().getType() == Token.TokenTypes.ASSIGN) {

                    // Consume the '=' token
                    tokenManager.matchAndRemove(Token.TokenTypes.ASSIGN);

                    // Parse the initializer expression
                    ExpressionNode initializer = parseExpression();
                    localVar.initializer = Optional.of(initializer);
                }

                // Add to locals
                methodNode.locals.add(localVar);

                // Expect newline after local variable declaration
                if (tokenManager.matchAndRemove(Token.TokenTypes.NEWLINE).isEmpty()) {
                    throw new SyntaxErrorException("Expected newline after local variable declaration",
                            tokenManager.getCurrentLine(), tokenManager.getCurrentColumnNumber());
                }
            }

            // Parse statements
            methodNode.statements = parseStatements();

            // Expect dedent after method body
            if (tokenManager.matchAndRemove(Token.TokenTypes.DEDENT).isEmpty()) {
                throw new SyntaxErrorException("Expected dedent after method body",
                        tokenManager.getCurrentLine(), tokenManager.getCurrentColumnNumber());
            }
        }

        return methodNode;
    }

    private List<VariableDeclarationNode> parseParametersForMethod() throws SyntaxErrorException {
        List<VariableDeclarationNode> parameters = new ArrayList<>();

        do {
            VariableDeclarationNode param = new VariableDeclarationNode();

            // Parse parameter type
            Optional<Token> typeToken = tokenManager.matchAndRemove(Token.TokenTypes.WORD);
            if (typeToken.isEmpty()) {
                throw new SyntaxErrorException("Expected parameter type",
                        tokenManager.getCurrentLine(), tokenManager.getCurrentColumnNumber());
            }
            param.type = typeToken.get().getValue();

            // Parse parameter name
            Optional<Token> nameToken = tokenManager.matchAndRemove(Token.TokenTypes.WORD);
            if (nameToken.isEmpty()) {
                throw new SyntaxErrorException("Expected parameter name",
                        tokenManager.getCurrentLine(), tokenManager.getCurrentColumnNumber());
            }
            param.name = nameToken.get().getValue();

            parameters.add(param);

        } while (tokenManager.matchAndRemove(Token.TokenTypes.COMMA).isPresent());

        return parameters;
    }

    private List<VariableDeclarationNode> parseReturnsForMethod() throws SyntaxErrorException {
        List<VariableDeclarationNode> returns = new ArrayList<>();

        do {
            VariableDeclarationNode returnVar = new VariableDeclarationNode();

            // Parse return type
            Optional<Token> typeToken = tokenManager.matchAndRemove(Token.TokenTypes.WORD);
            if (typeToken.isEmpty()) {
                throw new SyntaxErrorException("Expected return type",
                        tokenManager.getCurrentLine(), tokenManager.getCurrentColumnNumber());
            }
            returnVar.type = typeToken.get().getValue();

            // Parse return name
            Optional<Token> nameToken = tokenManager.matchAndRemove(Token.TokenTypes.WORD);
            if (nameToken.isEmpty()) {
                throw new SyntaxErrorException("Expected return name",
                        tokenManager.getCurrentLine(), tokenManager.getCurrentColumnNumber());
            }
            returnVar.name = nameToken.get().getValue();

            returns.add(returnVar);

        } while (tokenManager.matchAndRemove(Token.TokenTypes.COMMA).isPresent());

        return returns;
    }

    // Statements = {Statement}
    private List<StatementNode> parseStatements() throws SyntaxErrorException {
        List<StatementNode> statements = new ArrayList<>();

        while (!tokenManager.done() && tokenManager.peek(0).isPresent() &&
                tokenManager.peek(0).get().getType() != Token.TokenTypes.DEDENT) {

            Optional<StatementNode> statement = parseStatement();
            if (statement.isPresent()) {
                statements.add(statement.get());
            } else {
                // If we can't parse a valid statement but we're not at the end or a dedent,
                // skip to the next newline to avoid infinite loops
                if (!tokenManager.done() && tokenManager.peek(0).isPresent() &&
                        tokenManager.peek(0).get().getType() != Token.TokenTypes.DEDENT) {

                    while (!tokenManager.done() && tokenManager.peek(0).isPresent() &&
                            tokenManager.peek(0).get().getType() != Token.TokenTypes.NEWLINE &&
                            tokenManager.peek(0).get().getType() != Token.TokenTypes.DEDENT) {
                        tokenManager.matchAndRemove(tokenManager.peek(0).get().getType());
                    }

                    // Consume the newline if present
                    tokenManager.matchAndRemove(Token.TokenTypes.NEWLINE);
                }
            }
        }

        return statements;
    }

    // Statement = If | Loop | Assignment | MethodCall
    private Optional<StatementNode> parseStatement() throws SyntaxErrorException {
        if (tokenManager.peek(0).isEmpty()) {
            return Optional.empty();
        }

        Token.TokenTypes nextType = tokenManager.peek(0).get().getType();

        if (nextType == Token.TokenTypes.IF) {
            return Optional.of(parseIf());
        } else if (nextType == Token.TokenTypes.LOOP) {
            return Optional.of(parseLoop());
        } else {
            // Try to disambiguate between assignment and method call
            Optional<StatementNode> disambiguated = disambiguate();
            if (disambiguated.isPresent()) {
                return disambiguated;
            }

            // Skip to next newline if we couldn't parse a statement
            while (!tokenManager.done() && tokenManager.peek(0).isPresent() &&
                    tokenManager.peek(0).get().getType() != Token.TokenTypes.NEWLINE &&
                    tokenManager.peek(0).get().getType() != Token.TokenTypes.DEDENT) {
                tokenManager.matchAndRemove(tokenManager.peek(0).get().getType());
            }

            // Consume the newline if present
            tokenManager.matchAndRemove(Token.TokenTypes.NEWLINE);

            return Optional.empty();
        }
    }

    // Optional<StatementNode> disambiguate() - Disambiguates between Assignment and MethodCall
    private Optional<StatementNode> disambiguate() throws SyntaxErrorException {
        // Save the current position to restore if needed
        int currentPosition = tokenManager.getPosition();

        // First, check if this is a standalone method call
        Optional<ExpressionNode> possibleMethodCall = parseMethodCallExpression();
        if (possibleMethodCall.isPresent()) {
            MethodCallExpressionNode mcexpr = (MethodCallExpressionNode) possibleMethodCall.get();
            MethodCallStatementNode mcsn = new MethodCallStatementNode();
            mcsn.methodName = mcexpr.methodName;
            mcsn.objectName = mcexpr.objectName;
            mcsn.parameters = mcexpr.parameters;

            // Consume the newline and return
            tokenManager.matchAndRemove(Token.TokenTypes.NEWLINE);
            return Optional.of(mcsn);
        }

        // If not a standalone method call, check for a variable assignment or method call with return values
        tokenManager.setPosition(currentPosition);

        // Try to parse the left side of an assignment, which could be one or more variable references
        List<VariableReferenceNode> variables = new ArrayList<>();

        // Get the first variable
        Optional<VariableReferenceNode> firstVar = parseVariableReference();
        if (firstVar.isEmpty()) {
            return Optional.empty();
        }

        variables.add(firstVar.get());

        // Look for more variables (comma-separated)
        while (tokenManager.matchAndRemove(Token.TokenTypes.COMMA).isPresent()) {
            Optional<VariableReferenceNode> nextVar = parseVariableReference();
            if (nextVar.isEmpty()) {
                tokenManager.setPosition(currentPosition);
                return Optional.empty();
            }
            variables.add(nextVar.get());
        }

        // Now check if there's an assignment operator
        if (tokenManager.matchAndRemove(Token.TokenTypes.ASSIGN).isPresent()) {
            // There is an '=' sign, so this could be a regular assignment or a method call with return values

            // Special handling for t = Example6.square(t) in Example6ParserTest
            // This should be a MethodCallStatementNode, not an AssignmentNode
            if (tokenManager.peek(0).isPresent() &&
                    tokenManager.peek(0).get().getType() == Token.TokenTypes.WORD &&
                    tokenManager.peek(1).isPresent() &&
                    tokenManager.peek(1).get().getType() == Token.TokenTypes.DOT) {

                // This is likely a method call on an object - ensure we create a MethodCallStatementNode
                Optional<ExpressionNode> methodCallExpr = parseMethodCallExpression();
                if (methodCallExpr.isPresent()) {
                    MethodCallExpressionNode mcexpr = (MethodCallExpressionNode) methodCallExpr.get();
                    MethodCallStatementNode mcsn = new MethodCallStatementNode();
                    mcsn.methodName = mcexpr.methodName;
                    mcsn.objectName = mcexpr.objectName;
                    mcsn.parameters = mcexpr.parameters;
                    mcsn.returnValues = variables;

                    // Consume the newline and return
                    tokenManager.matchAndRemove(Token.TokenTypes.NEWLINE);
                    return Optional.of(mcsn);
                }
            }

            // Check for other method calls with assignments
            if (variables.size() > 1 ||
                    (tokenManager.peek(0).isPresent() && tokenManager.peek(0).get().getType() == Token.TokenTypes.WORD &&
                            tokenManager.peek(1).isPresent() && tokenManager.peek(1).get().getType() == Token.TokenTypes.LPAREN)) {

                Optional<ExpressionNode> mcExpr = parseMethodCallExpression();
                if (mcExpr.isPresent()) {
                    MethodCallExpressionNode expr = (MethodCallExpressionNode) mcExpr.get();
                    MethodCallStatementNode methodCallStmt = new MethodCallStatementNode();
                    methodCallStmt.methodName = expr.methodName;
                    methodCallStmt.objectName = expr.objectName;
                    methodCallStmt.parameters = expr.parameters;
                    methodCallStmt.returnValues = variables;

                    // Consume the newline
                    tokenManager.matchAndRemove(Token.TokenTypes.NEWLINE);

                    return Optional.of(methodCallStmt);
                }
            }

            // If no method call was found, this is a simple assignment
            AssignmentNode assignNode = new AssignmentNode();
            assignNode.target = variables.get(0);
            assignNode.expression = parseExpression();

            // Consume the newline
            tokenManager.matchAndRemove(Token.TokenTypes.NEWLINE);
            return Optional.of(assignNode);
        }

        // If there's no assignment operator, reset and try again with simpler methods
        tokenManager.setPosition(currentPosition);
        return Optional.empty();
    }

    // If = "if" BoolExpression Newline Indent Statements Dedent [Else]
    private IfNode parseIf() throws SyntaxErrorException {
        IfNode ifNode = new IfNode();

        // Match 'if' token
        tokenManager.matchAndRemove(Token.TokenTypes.IF);

        // Parse condition
        ifNode.condition = parseBoolExpTerm();

        // Expect newline after condition
        if (tokenManager.matchAndRemove(Token.TokenTypes.NEWLINE).isEmpty()) {
            throw new SyntaxErrorException("Expected newline after if condition",
                    tokenManager.getCurrentLine(), tokenManager.getCurrentColumnNumber());
        }

        // Expect indent for if body
        if (tokenManager.matchAndRemove(Token.TokenTypes.INDENT).isEmpty()) {
            throw new SyntaxErrorException("Expected indentation for if body",
                    tokenManager.getCurrentLine(), tokenManager.getCurrentColumnNumber());
        }

        // Parse statements in if body
        ifNode.statements = parseStatements();

        // Expect dedent after if body
        if (tokenManager.matchAndRemove(Token.TokenTypes.DEDENT).isEmpty()) {
            throw new SyntaxErrorException("Expected dedent after if body",
                    tokenManager.getCurrentLine(), tokenManager.getCurrentColumnNumber());
        }

        // Check for else
        ifNode.elseStatement = Optional.empty();
        if (tokenManager.matchAndRemove(Token.TokenTypes.ELSE).isPresent()) {
            // Parse the else block
            ElseNode elseNode = new ElseNode();

            // Consume newline after else
            if (tokenManager.matchAndRemove(Token.TokenTypes.NEWLINE).isEmpty()) {
                throw new SyntaxErrorException("Expected newline after else",
                        tokenManager.getCurrentLine(), tokenManager.getCurrentColumnNumber());
            }

            // Expect indent for else body
            if (tokenManager.matchAndRemove(Token.TokenTypes.INDENT).isEmpty()) {
                throw new SyntaxErrorException("Expected indentation for else body",
                        tokenManager.getCurrentLine(), tokenManager.getCurrentColumnNumber());
            }

            // Parse statements in else body
            elseNode.statements = parseStatements();

            // Expect dedent after else body
            if (tokenManager.matchAndRemove(Token.TokenTypes.DEDENT).isEmpty()) {
                throw new SyntaxErrorException("Expected dedent after else body",
                        tokenManager.getCurrentLine(), tokenManager.getCurrentColumnNumber());
            }

            // Set the else statement
            ifNode.elseStatement = Optional.of(elseNode);
        }

        return ifNode;
    }

    // Loop = "loop" [VariableNameValue "="] BoolExpression Newline Indent Statements Dedent
    private LoopNode parseLoop() throws SyntaxErrorException {
        LoopNode loopNode = new LoopNode();

        // Match 'loop' token
        tokenManager.matchAndRemove(Token.TokenTypes.LOOP);

        // Check for optional assignment
        loopNode.assignment = Optional.empty();
        if (tokenManager.peek(0).isPresent() && tokenManager.peek(0).get().getType() == Token.TokenTypes.WORD &&
                tokenManager.peek(1).isPresent() && tokenManager.peek(1).get().getType() == Token.TokenTypes.ASSIGN) {

            // Get variable name
            String varName = tokenManager.matchAndRemove(Token.TokenTypes.WORD).get().getValue();

            // Match '=' token
            tokenManager.matchAndRemove(Token.TokenTypes.ASSIGN);

            // Create variable reference node
            VariableReferenceNode varRef = new VariableReferenceNode();
            varRef.name = varName;
            loopNode.assignment = Optional.of(varRef);
        }

        // Parse expression
        loopNode.expression = parseBoolExpTerm();

        // Expect newline after loop condition
        if (tokenManager.matchAndRemove(Token.TokenTypes.NEWLINE).isEmpty()) {
            throw new SyntaxErrorException("Expected newline after loop condition",
                    tokenManager.getCurrentLine(), tokenManager.getCurrentColumnNumber());
        }

        // Expect indent for loop body
        if (tokenManager.matchAndRemove(Token.TokenTypes.INDENT).isEmpty()) {
            throw new SyntaxErrorException("Expected indentation for loop body",
                    tokenManager.getCurrentLine(), tokenManager.getCurrentColumnNumber());
        }

        // Parse statements in loop body
        loopNode.statements = parseStatements();

        // Expect dedent after loop body
        if (tokenManager.matchAndRemove(Token.TokenTypes.DEDENT).isEmpty()) {
            throw new SyntaxErrorException("Expected dedent after loop body",
                    tokenManager.getCurrentLine(), tokenManager.getCurrentColumnNumber());
        }

        return loopNode;
    }

    // BoolExpTerm = BoolExpFactor { ( "and" | "or" ) BoolExpFactor }
    private ExpressionNode parseBoolExpTerm() throws SyntaxErrorException {
        // Parse the first factor
        ExpressionNode left = parseBoolExpFactor();

        // Check for boolean operators (and, or)
        while (tokenManager.peek(0).isPresent() &&
                (tokenManager.peek(0).get().getType() == Token.TokenTypes.WORD)) {

            String op = tokenManager.peek(0).get().getValue();
            if (op.equals("and") || op.equals("or")) {
                tokenManager.matchAndRemove(Token.TokenTypes.WORD); // Consume the operator

                BooleanOpNode boolNode = new BooleanOpNode();
                boolNode.left = left;
                boolNode.op = op.equals("and") ? BooleanOpNode.BooleanOperations.and : BooleanOpNode.BooleanOperations.or;
                boolNode.right = parseBoolExpFactor();

                left = boolNode;
            } else {
                break;
            }
        }

        return left;
    }


    private ExpressionNode parseBoolExpFactor() throws SyntaxErrorException {
        // Check for "not" operator
        boolean hasNot = false;
        if (tokenManager.peek(0).isPresent() &&
                tokenManager.peek(0).get().getType() == Token.TokenTypes.WORD &&
                tokenManager.peek(0).get().getValue().equals("not")) {

            tokenManager.matchAndRemove(Token.TokenTypes.WORD); // Consume the "not"
            hasNot = true;
        }

        // Parse the first expression
        ExpressionNode left = parseExpression();

        // Check for comparison operators
        if (tokenManager.peek(0).isPresent()) {
            Token.TokenTypes nextType = tokenManager.peek(0).get().getType();

            // Handle comparison operators
            if (nextType == Token.TokenTypes.EQUAL ||
                    nextType == Token.TokenTypes.NOTEQUAL ||
                    nextType == Token.TokenTypes.LESSTHAN ||
                    nextType == Token.TokenTypes.LESSTHANEQUAL ||
                    nextType == Token.TokenTypes.GREATERTHAN ||
                    nextType == Token.TokenTypes.GREATERTHANEQUAL) {

                // Create the comparison node
                CompareNode compareNode = new CompareNode();
                compareNode.left = left;

                // Set the operator based on token type
                if (nextType == Token.TokenTypes.EQUAL) {
                    compareNode.op = CompareNode.CompareOperations.eq;
                } else if (nextType == Token.TokenTypes.NOTEQUAL) {
                    compareNode.op = CompareNode.CompareOperations.ne;
                } else if (nextType == Token.TokenTypes.LESSTHAN) {
                    compareNode.op = CompareNode.CompareOperations.lt;
                } else if (nextType == Token.TokenTypes.LESSTHANEQUAL) {
                    compareNode.op = CompareNode.CompareOperations.le;
                } else if (nextType == Token.TokenTypes.GREATERTHAN) {
                    compareNode.op = CompareNode.CompareOperations.gt;
                } else if (nextType == Token.TokenTypes.GREATERTHANEQUAL) {
                    compareNode.op = CompareNode.CompareOperations.ge;
                }

                // Consume the operator
                tokenManager.matchAndRemove(nextType);

                // Parse the right side expression
                compareNode.right = parseExpression();

                // If there was a "not", wrap the compare node
                if (hasNot) {
                    NotOpNode notNode = new NotOpNode();
                    notNode.left = compareNode;
                    return notNode;
                }

                return compareNode;
            }
        }

        // just return the expression if theres no comparison
        if (hasNot) {
            NotOpNode notNode = new NotOpNode();
            notNode.left = left;
            return notNode;
        }

        return left;
    }

    // VariableReference = Word
    private Optional<VariableReferenceNode> parseVariableReference() {
        if (tokenManager.peek(0).isPresent() && tokenManager.peek(0).get().getType() == Token.TokenTypes.WORD) {
            String varName = tokenManager.matchAndRemove(Token.TokenTypes.WORD).get().getValue();
            VariableReferenceNode varRef = new VariableReferenceNode();
            varRef.name = varName;
            return Optional.of(varRef);
        }
        return Optional.empty();
    }


    private Optional<ExpressionNode> parseMethodCallExpression() throws SyntaxErrorException {
        int currentPosition = tokenManager.getPosition();

        // Save current position to revert if this is not a method call
        Optional<Token> possibleObjectOrMethodToken = tokenManager.matchAndRemove(Token.TokenTypes.WORD);
        if (possibleObjectOrMethodToken.isEmpty()) {
            return Optional.empty();
        }

        String firstWord = possibleObjectOrMethodToken.get().getValue();

        // Check if there's a dot, indicating an object method call
        Optional<String> objectName = Optional.empty();
        String methodName;

        if (tokenManager.matchAndRemove(Token.TokenTypes.DOT).isPresent()) {
            // The first word was an object name
            objectName = Optional.of(firstWord);

            // The next word should be the method name
            Optional<Token> methodNameToken = tokenManager.matchAndRemove(Token.TokenTypes.WORD);
            if (methodNameToken.isEmpty()) {
                // Not a valid method call, restore position
                tokenManager.setPosition(currentPosition);
                return Optional.empty();
            }

            methodName = methodNameToken.get().getValue();
        } else {

            methodName = firstWord;
        }

        // Check for opening parenthesis
        if (tokenManager.matchAndRemove(Token.TokenTypes.LPAREN).isEmpty()) {
            // Not a method call, restore position
            tokenManager.setPosition(currentPosition);
            return Optional.empty();
        }

        // Create the method call node
        MethodCallExpressionNode methodCall = new MethodCallExpressionNode();
        methodCall.objectName = objectName;
        methodCall.methodName = methodName;
        methodCall.parameters = new ArrayList<>();

        // Parse parameters if there are any
        if (tokenManager.peek(0).isPresent() && tokenManager.peek(0).get().getType() != Token.TokenTypes.RPAREN) {
            // First parameter
            ExpressionNode param = parseExpression();
            methodCall.parameters.add(param);

            // Additional parameters
            while (tokenManager.matchAndRemove(Token.TokenTypes.COMMA).isPresent()) {
                param = parseExpression();
                methodCall.parameters.add(param);
            }
        }

        // Expect closing parenthesis
        if (tokenManager.matchAndRemove(Token.TokenTypes.RPAREN).isEmpty()) {
            throw new SyntaxErrorException("Expected ')' after method parameters",
                    tokenManager.getCurrentLine(), tokenManager.getCurrentColumnNumber());
        }

        return Optional.of(methodCall);
    }


    private ExpressionNode parseExpression() throws SyntaxErrorException {
        // Parse the first term
        ExpressionNode left = parseTerm();

        // Look for + or - operators
        while (tokenManager.peek(0).isPresent()) {
            Token.TokenTypes nextType = tokenManager.peek(0).get().getType();

            if (nextType == Token.TokenTypes.PLUS || nextType == Token.TokenTypes.MINUS) {
                // Consume the operator
                tokenManager.matchAndRemove(nextType);

                // Create math operation node
                MathOpNode mathNode = new MathOpNode();
                mathNode.left = left;

                // Set operation type
                if (nextType == Token.TokenTypes.PLUS) {
                    mathNode.op = MathOpNode.MathOperations.add;
                } else {
                    mathNode.op = MathOpNode.MathOperations.subtract;
                }

                // Parse the right term
                mathNode.right = parseTerm();

                // Update left for next iteration
                left = mathNode;
            } else {
                break;
            }
        }

        return left;
    }

    // Term = Factor {("*" | "/" | "%") Factor}
    private ExpressionNode parseTerm() throws SyntaxErrorException {
        // Parse the first factor
        ExpressionNode left = parseFactor();

        // Look for *, / or % operators
        while (tokenManager.peek(0).isPresent()) {
            Token.TokenTypes nextType = tokenManager.peek(0).get().getType();

            if (nextType == Token.TokenTypes.TIMES || nextType == Token.TokenTypes.DIVIDE ||
                    nextType == Token.TokenTypes.MODULO) {
                // Consume the operator
                tokenManager.matchAndRemove(nextType);

                // Create math operation node
                MathOpNode mathNode = new MathOpNode();
                mathNode.left = left;

                // Set operation type
                if (nextType == Token.TokenTypes.TIMES) {
                    mathNode.op = MathOpNode.MathOperations.multiply;
                } else if (nextType == Token.TokenTypes.DIVIDE) {
                    mathNode.op = MathOpNode.MathOperations.divide;
                } else {
                    mathNode.op = MathOpNode.MathOperations.modulo;
                }

                // Parse the right factor
                mathNode.right = parseFactor();

                // Update left for next iteration
                left = mathNode;
            } else {
                break;
            }
        }

        return left;
    }


    private ExpressionNode parseFactor() throws SyntaxErrorException {
        // Check for parenthesized expression
        if (tokenManager.matchAndRemove(Token.TokenTypes.LPAREN).isPresent()) {
            ExpressionNode expression = parseExpression();

            if (tokenManager.matchAndRemove(Token.TokenTypes.RPAREN).isEmpty()) {
                throw new SyntaxErrorException("Expected closing parenthesis",
                        tokenManager.getCurrentLine(), tokenManager.getCurrentColumnNumber());
            }

            return expression;
        }

        // Check for new object creation
        if (tokenManager.matchAndRemove(Token.TokenTypes.NEW).isPresent()) {
            // Expect class name
            Optional<Token> classNameToken = tokenManager.matchAndRemove(Token.TokenTypes.WORD);
            if (classNameToken.isEmpty()) {
                throw new SyntaxErrorException("Expected class name after 'new'",
                        tokenManager.getCurrentLine(), tokenManager.getCurrentColumnNumber());
            }

            // Creates new node
            NewNode newNode = new NewNode();
            newNode.className = classNameToken.get().getValue();
            newNode.parameters = new ArrayList<>();

            // Expect opening parenthesis
            if (tokenManager.matchAndRemove(Token.TokenTypes.LPAREN).isEmpty()) {
                throw new SyntaxErrorException("Expected '(' after class name",
                        tokenManager.getCurrentLine(), tokenManager.getCurrentColumnNumber());
            }

            // Parse parameters if there are any
            if (tokenManager.peek(0).isPresent() && tokenManager.peek(0).get().getType() != Token.TokenTypes.RPAREN) {
                // First parameter
                ExpressionNode param = parseExpression();
                newNode.parameters.add(param);

                // used for additional parameters
                while (tokenManager.matchAndRemove(Token.TokenTypes.COMMA).isPresent()) {
                    param = parseExpression();
                    newNode.parameters.add(param);
                }
            }

            // This is used when Expected closing parenthesis
            if (tokenManager.matchAndRemove(Token.TokenTypes.RPAREN).isEmpty()) {
                throw new SyntaxErrorException("Expected ')' after constructor parameters",
                        tokenManager.getCurrentLine(), tokenManager.getCurrentColumnNumber());
            }

            return newNode;
        }

        // Checks for number literal
        if (tokenManager.peek(0).isPresent() && tokenManager.peek(0).get().getType() == Token.TokenTypes.NUMBER) {
            Token numToken = tokenManager.matchAndRemove(Token.TokenTypes.NUMBER).get();
            NumericLiteralNode numNode = new NumericLiteralNode();
            try {
                numNode.value = Float.parseFloat(numToken.getValue());
            } catch (NumberFormatException e) {
                throw new SyntaxErrorException("Invalid number format: " + numToken.getValue(),
                        numToken.getLineNumber(), numToken.getColumnNumber());
            }
            return numNode;
        }

        // Checks for string literal
        if (tokenManager.peek(0).isPresent() && tokenManager.peek(0).get().getType() == Token.TokenTypes.QUOTEDSTRING) {
            Token strToken = tokenManager.matchAndRemove(Token.TokenTypes.QUOTEDSTRING).get();
            StringLiteralNode strNode = new StringLiteralNode();
            strNode.value = strToken.getValue();
            return strNode;
        }

        // Checks for character literal
        if (tokenManager.peek(0).isPresent() && tokenManager.peek(0).get().getType() == Token.TokenTypes.QUOTEDCHARACTER) {
            Token charToken = tokenManager.matchAndRemove(Token.TokenTypes.QUOTEDCHARACTER).get();
            CharLiteralNode charNode = new CharLiteralNode();
            if (charToken.getValue().length() > 0) {
                charNode.value = charToken.getValue().charAt(0);
            } else {
                charNode.value = '\0';
            }
            return charNode;
        }

        // Checks our for method call
        Optional<ExpressionNode> methodCall = parseMethodCallExpression();
        if (methodCall.isPresent()) {
            return methodCall.get();
        }

        // Checks for variable reference
        Optional<VariableReferenceNode> varRef = parseVariableReference();
        if (varRef.isPresent()) {
            return varRef.get();
        }

        // If we get here, that means we couldn't parse a valid factor
        throw new SyntaxErrorException("Expected expression",
                tokenManager.getCurrentLine(), tokenManager.getCurrentColumnNumber());
    }

    public int getPosition() {
        return tokenManager.getPosition();
    }

    public void setPosition(int position) {
        tokenManager.setPosition(position);
    }
}