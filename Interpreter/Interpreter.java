package Interpreter;

import AST.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Optional;

public class Interpreter {
    private final TranNode tranNode;
    private final HashMap<String, ClassNode> classMap = new HashMap<>();
    private final HashMap<String, BuiltInMethodDeclarationNode> builtInMethods = new HashMap<>();

    /** Constructor - get the interpreter ready to run. Set members from parameters and "prepare" the class.
     *
     * Store the tran node.
     * Add any built-in methods to the AST
     * @param top - the head of the AST
     */
    public Interpreter(TranNode top) {
        this.tranNode = top;

        // Build the class map for faster lookup
        for (ClassNode classNode : tranNode.Classes) {
            classMap.put(classNode.name, classNode);
        }

        // Add console class with built-in write method
        ClassNode consoleClass = new ClassNode();
        consoleClass.name = "console";

        BuiltInMethodDeclarationNode writeMethod = new ConsoleWrite();
        writeMethod.name = "write";
        writeMethod.isShared = true;
        writeMethod.isVariadic = true;

        consoleClass.methods.add(writeMethod);
        tranNode.Classes.add(consoleClass);
        classMap.put("console", consoleClass);

        // Add boolean class with true/false constants
        ClassNode booleanClass = new ClassNode();
        booleanClass.name = "boolean";
        tranNode.Classes.add(booleanClass);
        classMap.put("boolean", booleanClass);
    }

    /**
     * This is the public interface to the interpreter. After parsing, we will create an interpreter and call start to
     * start interpreting the code.
     *
     * Search the classes in Tran for a method that is "isShared", named "start", that is not private and has no parameters
     * Call "InterpretMethodCall" on that method, then return.
     * Throw an exception if no such method exists.
     */
    public void start() {
        // Find the "start" method
        for (ClassNode classNode : tranNode.Classes) {
            for (MethodDeclarationNode method : classNode.methods) {
                if (method.isShared && !method.isPrivate && method.name.equals("start") && method.parameters.isEmpty()) {
                    // Create a new instance of the class
                    ObjectIDT object = instantiateObject(classNode);

                    // Call the start method on this object
                    interpretMethodCall(Optional.of(object), method, new ArrayList<>());
                    return;
                }
            }
        }

        throw new RuntimeException("No 'start' method found");
    }

    /**
     * Create a new ObjectIDT for a specific class
     * @param classNode The class to instantiate
     * @return The new object
     */
    private ObjectIDT instantiateObject(ClassNode classNode) {
        ObjectIDT object = new ObjectIDT(classNode);

        // Initialize all member variables with default values
        for (MemberNode member : classNode.members) {
            object.members.put(member.declaration.name, instantiate(member.declaration.type));
        }

        return object;
    }

    //              Running Methods

    /**
     * Find the method (local to this class, shared (like Java's system.out.print), or a method on another class)
     * Evaluate the parameters to have a list of values
     * Use interpretMethodCall() to actually run the method.
     *
     * Call GetParameters() to get the parameter value list
     * Find the method. This is tricky - there are several cases:
     * someLocalMethod() - has NO object name. Look in "object"
     * console.write() - the objectName is a CLASS and the method is shared
     * bestStudent.getGPA() - the objectName is a local or a member
     *
     * Once you find the method, call InterpretMethodCall() on it. Return the list that it returns.
     * Throw an exception if we can't find a match.
     * @param object - the object we are inside right now (might be empty)
     * @param locals - the current local variables
     * @param mc - the method call
     * @return - the return values
     */
    private List<InterpreterDataType> findMethodForMethodCallAndRunIt(Optional<ObjectIDT> object, HashMap<String, InterpreterDataType> locals, MethodCallStatementNode mc) {
        // Get parameter values
        List<InterpreterDataType> parameterValues = getParameters(object, locals, mc);

        // Find the appropriate method
        if (mc.objectName.isPresent()) {
            // Method is on an object - find the object first
            String objName = mc.objectName.get();

            // Check if it's a class name
            if (classMap.containsKey(objName)) {
                // It's a class, find a shared method
                ClassNode classNode = classMap.get(objName);
                for (MethodDeclarationNode method : classNode.methods) {
                    if (method.isShared && method.name.equals(mc.methodName) &&
                            (method instanceof BuiltInMethodDeclarationNode || method.parameters.size() == parameterValues.size())) {

                        // This is likely a static method call
                        ObjectIDT classInstance = instantiateObject(classNode);
                        return interpretMethodCall(Optional.of(classInstance), method, parameterValues);
                    }
                }
            } else {
                // It's a variable name - look in locals first
                InterpreterDataType obj = findVariable(objName, locals, object);

                if (obj instanceof ObjectIDT) {
                    ObjectIDT objectIDT = (ObjectIDT) obj;

                    // Find the method in the object's class
                    for (MethodDeclarationNode method : objectIDT.astNode.methods) {
                        if (method.name.equals(mc.methodName) &&
                                (method instanceof BuiltInMethodDeclarationNode || method.parameters.size() == parameterValues.size())) {
                            return interpretMethodCall(Optional.of(objectIDT), method, parameterValues);
                        }
                    }
                } else if (obj instanceof ReferenceIDT) {
                    ReferenceIDT refIDT = (ReferenceIDT) obj;
                    if (refIDT.refersTo.isPresent()) {
                        // Find the method in the referenced object's class
                        for (MethodDeclarationNode method : refIDT.refersTo.get().astNode.methods) {
                            if (method.name.equals(mc.methodName) &&
                                    (method instanceof BuiltInMethodDeclarationNode || method.parameters.size() == parameterValues.size())) {
                                return interpretMethodCall(refIDT.refersTo, method, parameterValues);
                            }
                        }
                    }
                }
            }
        } else if (object.isPresent()) {
            // No object name - look in the current object for the method
            for (MethodDeclarationNode method : object.get().astNode.methods) {
                if (method.name.equals(mc.methodName) &&
                        (method instanceof BuiltInMethodDeclarationNode || method.parameters.size() == parameterValues.size())) {
                    return interpretMethodCall(object, method, parameterValues);
                }
            }
        }

        throw new RuntimeException("Could not find method: " + mc.methodName);
    }

    /**
     * Run a "prepared" method (found, parameters evaluated)
     * This is split from findMethodForMethodCallAndRunIt() because there are a few cases where we don't need to do the finding:
     * in start() and dealing with loops with iterator objects, for example.
     *
     * Check to see if "m" is a built-in. If so, call Execute() on it and return
     * Make local variables, per "m"
     * If the number of passed in values doesn't match m's "expectations", throw
     * Add the parameters by name to locals.
     * Call InterpretStatementBlock
     * Build the return list - find the names from "m", then get the values for those names and add them to the list.
     * @param object - The object this method is being called on (might be empty for shared)
     * @param m - Which method is being called
     * @param values - The values to be passed in
     * @return the returned values from the method
     */
    private List<InterpreterDataType> interpretMethodCall(Optional<ObjectIDT> object, MethodDeclarationNode m, List<InterpreterDataType> values) {
        // Check if this is a built-in method
        if (m instanceof BuiltInMethodDeclarationNode) {
            return ((BuiltInMethodDeclarationNode) m).Execute(values);
        }

        // Create locals map for this method
        HashMap<String, InterpreterDataType> locals = new HashMap<>();

        // Add parameters to locals
        if (m.parameters.size() != values.size() && !(m instanceof BuiltInMethodDeclarationNode && ((BuiltInMethodDeclarationNode) m).isVariadic)) {
            throw new RuntimeException("Method " + m.name + " expected " + m.parameters.size() +
                    " parameters but got " + values.size());
        }

        for (int i = 0; i < m.parameters.size(); i++) {
            locals.put(m.parameters.get(i).name, values.get(i));
        }

        // Add local variables
        for (VariableDeclarationNode localVar : m.locals) {
            locals.put(localVar.name, instantiate(localVar.type));

            // Handle initializers if present
            if (localVar.initializer.isPresent()) {
                InterpreterDataType initValue = evaluate(locals, object, localVar.initializer.get());
                locals.get(localVar.name).Assign(initValue);
            }
        }

        // Create return variables and add them to locals
        for (VariableDeclarationNode returnVar : m.returns) {
            locals.put(returnVar.name, instantiate(returnVar.type));
        }

        // Execute the method statements
        interpretStatementBlock(object, m.statements, locals);

        // Collect return values
        List<InterpreterDataType> returnValues = new LinkedList<>();
        for (VariableDeclarationNode returnVar : m.returns) {
            returnValues.add(findVariable(returnVar.name, locals, object));
        }

        return returnValues;
    }

    //              Running Constructors

    /**
     * This is a special case of the code for methods. Just different enough to make it worthwhile to split it out.
     *
     * Call GetParameters() to populate a list of IDT's
     * Call GetClassByName() to find the class for the constructor
     * If we didn't find the class, throw an exception
     * Find a constructor that is a good match - use DoesConstructorMatch()
     * Call InterpretConstructorCall() on the good match
     * @param callerObj - the object that we are inside when we called the constructor
     * @param locals - the current local variables (used to fill parameters)
     * @param mc  - the method call for this construction
     * @param newOne - the object that we just created that we are calling the constructor for
     */
    private void findConstructorAndRunIt(Optional<ObjectIDT> callerObj, HashMap<String, InterpreterDataType> locals, MethodCallStatementNode mc, ObjectIDT newOne) {
        // Get parameter values
        List<InterpreterDataType> parameterValues = getParameters(callerObj, locals, mc);

        // Look for a matching constructor
        for (ConstructorNode constructor : newOne.astNode.constructors) {
            if (constructor.parameters.size() == parameterValues.size() || constructor.parameters.isEmpty()) {
                interpretConstructorCall(newOne, constructor, parameterValues);
                return;
            }
        }

        // If no constructors found, or none matched, and if there are no parameters, just return
        if (parameterValues.isEmpty()) {
            return;
        }

        throw new RuntimeException("No matching constructor found for class: " + newOne.astNode.name);
    }

    /**
     * Similar to interpretMethodCall, but "just different enough" - for example, constructors don't return anything.
     *
     * Creates local variables (as defined by the ConstructorNode), calls Instantiate() to do the creation
     * Checks to ensure that the right number of parameters were passed in, if not throw.
     * Adds the parameters (with the names from the ConstructorNode) to the locals.
     * Calls InterpretStatementBlock
     * @param object - the object that we allocated
     * @param c - which constructor is being called
     * @param values - the parameter values being passed to the constructor
     */
    private void interpretConstructorCall(ObjectIDT object, ConstructorNode c, List<InterpreterDataType> values) {
        // Create locals map for this constructor
        HashMap<String, InterpreterDataType> locals = new HashMap<>();

        // Check parameter count
        if (c.parameters.size() != values.size()) {
            throw new RuntimeException("Constructor expected " + c.parameters.size() +
                    " parameters but got " + values.size());
        }

        // Add parameters to locals
        for (int i = 0; i < c.parameters.size(); i++) {
            locals.put(c.parameters.get(i).name, values.get(i));
        }

        // Add local variables
        for (VariableDeclarationNode localVar : c.locals) {
            locals.put(localVar.name, instantiate(localVar.type));
        }

        // Execute the constructor statements
        interpretStatementBlock(Optional.of(object), c.statements, locals);
    }

    //              Running Instructions

    /**
     * Given a block (which could be from a method or an "if" or "loop" block, run each statement.
     * Blocks, by definition, do ever statement, so iterating over the statements makes sense.
     *
     * For each statement in statements:
     * check the type:
     *      For AssignmentNode, FindVariable() to get the target. Evaluate() the expression. Call Assign() on the target with the result of Evaluate()
     *      For MethodCallStatementNode, call doMethodCall(). Loop over the returned values and copy the into our local variables
     *      For LoopNode - there are 2 kinds.
     *          Setup:
     *          If this is a Loop over an iterator (an Object node whose class has "iterator" as an interface)
     *              Find the "getNext()" method; throw an exception if there isn't one
     *          Loop:
     *          While we are not done:
     *              if this is a boolean loop, Evaluate() to get true or false.
     *              if this is an iterator, call "getNext()" - it has 2 return values. The first is a boolean (was there another?), the second is a value
     *              If the loop has an assignment variable, populate it: for boolean loops, the true/false. For iterators, the "second value"
     *              If our answer from above is "true", InterpretStatementBlock() on the body of the loop.
     *       For If - Evaluate() the condition. If true, InterpretStatementBlock() on the if's statements. If not AND there is an else, InterpretStatementBlock on the else body.
     * @param object - the object that this statement block belongs to (used to get member variables and any members without an object)
     * @param statements - the statements to run
     * @param locals - the local variables
     */
    private void interpretStatementBlock(Optional<ObjectIDT> object, List<StatementNode> statements, HashMap<String, InterpreterDataType> locals) {
        for (StatementNode statement : statements) {
            if (statement instanceof AssignmentNode) {
                AssignmentNode assignNode = (AssignmentNode) statement;

                // Find the target variable
                InterpreterDataType target = findVariable(assignNode.target.name, locals, object);

                // Evaluate the expression
                InterpreterDataType value = evaluate(locals, object, assignNode.expression);

                // Assign the value to the target
                target.Assign(value);

            } else if (statement instanceof MethodCallStatementNode) {
                MethodCallStatementNode mcNode = (MethodCallStatementNode) statement;

                // Call the method
                List<InterpreterDataType> returnValues = findMethodForMethodCallAndRunIt(object, locals, mcNode);

                // Assign return values to variables
                for (int i = 0; i < mcNode.returnValues.size() && i < returnValues.size(); i++) {
                    InterpreterDataType target = findVariable(mcNode.returnValues.get(i).name, locals, object);
                    target.Assign(returnValues.get(i));
                }

            } else if (statement instanceof LoopNode) {
                LoopNode loopNode = (LoopNode) statement;

                while (true) {
                    // Evaluate the loop condition
                    InterpreterDataType condition = evaluate(locals, object, loopNode.expression);

                    boolean shouldContinue = false;
                    if (condition instanceof BooleanIDT) {
                        shouldContinue = ((BooleanIDT) condition).Value;
                    }

                    // If the loop has an assignment variable, assign the condition result to it
                    if (loopNode.assignment.isPresent()) {
                        InterpreterDataType target = findVariable(loopNode.assignment.get().name, locals, object);
                        target.Assign(condition);
                    }

                    // If condition is false, exit the loop
                    if (!shouldContinue) {
                        break;
                    }

                    // Execute the loop body
                    interpretStatementBlock(object, loopNode.statements, locals);
                }

            } else if (statement instanceof IfNode) {
                IfNode ifNode = (IfNode) statement;

                // Evaluate the condition
                InterpreterDataType condition = evaluate(locals, object, ifNode.condition);

                boolean conditionResult = false;
                if (condition instanceof BooleanIDT) {
                    conditionResult = ((BooleanIDT) condition).Value;
                }

                if (conditionResult) {
                    // Execute the if body
                    interpretStatementBlock(object, ifNode.statements, locals);
                } else if (ifNode.elseStatement.isPresent()) {
                    // Execute the else body
                    interpretStatementBlock(object, ifNode.elseStatement.get().statements, locals);
                }
            }
        }
    }

    /**
     *  evaluate() processes everything that is an expression - math, variables, boolean expressions.
     *  There is a good bit of recursion in here, since math and comparisons have left and right sides that need to be evaluated.
     *
     * See the How To Write an Interpreter document for examples
     * For each possible ExpressionNode, do the work to resolve it:
     * BooleanLiteralNode - create a new BooleanLiteralNode with the same value
     *      - Same for all of the basic data types
     * BooleanOpNode - Evaluate() left and right, then perform either and/or on the results.
     * CompareNode - Evaluate() both sides. Do good comparison for each data type
     * MathOpNode - Evaluate() both sides. If they are both numbers, do the math using the built-in operators. Also handle String + String as concatenation (like Java)
     * MethodCallExpression - call doMethodCall() and return the first value
     * VariableReferenceNode - call findVariable()
     * @param locals the local variables
     * @param object - the current object we are running
     * @param expression - some expression to evaluate
     * @return a value
     */
    private InterpreterDataType evaluate(HashMap<String, InterpreterDataType> locals, Optional<ObjectIDT> object, ExpressionNode expression) {
        if (expression instanceof VariableReferenceNode) {
            return findVariable(((VariableReferenceNode) expression).name, locals, object);

        } else if (expression instanceof NumericLiteralNode) {
            return new NumberIDT(((NumericLiteralNode) expression).value);

        } else if (expression instanceof StringLiteralNode) {
            return new StringIDT(((StringLiteralNode) expression).value);

        } else if (expression instanceof BooleanLiteralNode) {
            return new BooleanIDT(((BooleanLiteralNode) expression).value);

        } else if (expression instanceof CharLiteralNode) {
            return new CharIDT(((CharLiteralNode) expression).value);

        } else if (expression instanceof MathOpNode) {
            MathOpNode mathNode = (MathOpNode) expression;

            // Evaluate both sides
            InterpreterDataType left = evaluate(locals, object, mathNode.left);
            InterpreterDataType right = evaluate(locals, object, mathNode.right);

            // Handle number operations
            if (left instanceof NumberIDT && right instanceof NumberIDT) {
                float leftVal = ((NumberIDT) left).Value;
                float rightVal = ((NumberIDT) right).Value;
                float result = 0;

                switch (mathNode.op) {
                    case add:
                        result = leftVal + rightVal;
                        break;
                    case subtract:
                        result = leftVal - rightVal;
                        break;
                    case multiply:
                        result = leftVal * rightVal;
                        break;
                    case divide:
                        if (rightVal == 0) {
                            throw new RuntimeException("Division by zero");
                        }
                        result = leftVal / rightVal;
                        break;
                    case modulo:
                        if (rightVal == 0) {
                            throw new RuntimeException("Modulo by zero");
                        }
                        result = leftVal % rightVal;
                        break;
                }

                return new NumberIDT(result);
            }

            // Handle string concatenation
            if (mathNode.op == MathOpNode.MathOperations.add && left instanceof StringIDT) {
                return new StringIDT(((StringIDT) left).Value + right.toString());
            }

            throw new RuntimeException("Unsupported operation between types: " + left.getClass().getSimpleName() +
                    " and " + right.getClass().getSimpleName());

        } else if (expression instanceof CompareNode) {
            CompareNode compareNode = (CompareNode) expression;

            // Evaluate both sides
            InterpreterDataType left = evaluate(locals, object, compareNode.left);
            InterpreterDataType right = evaluate(locals, object, compareNode.right);

            boolean result = false;

            // Handle numeric comparisons
            if (left instanceof NumberIDT && right instanceof NumberIDT) {
                float leftVal = ((NumberIDT) left).Value;
                float rightVal = ((NumberIDT) right).Value;

                switch (compareNode.op) {
                    case eq:
                        result = leftVal == rightVal;
                        break;
                    case ne:
                        result = leftVal != rightVal;
                        break;
                    case lt:
                        result = leftVal < rightVal;
                        break;
                    case le:
                        result = leftVal <= rightVal;
                        break;
                    case gt:
                        result = leftVal > rightVal;
                        break;
                    case ge:
                        result = leftVal >= rightVal;
                        break;
                }
            }
            // Handle string comparisons
            else if (left instanceof StringIDT && right instanceof StringIDT) {
                String leftVal = ((StringIDT) left).Value;
                String rightVal = ((StringIDT) right).Value;

                switch (compareNode.op) {
                    case eq:
                        result = leftVal.equals(rightVal);
                        break;
                    case ne:
                        result = !leftVal.equals(rightVal);
                        break;
                    case lt:
                        result = leftVal.compareTo(rightVal) < 0;
                        break;
                    case le:
                        result = leftVal.compareTo(rightVal) <= 0;
                        break;
                    case gt:
                        result = leftVal.compareTo(rightVal) > 0;
                        break;
                    case ge:
                        result = leftVal.compareTo(rightVal) >= 0;
                        break;
                }
            }

            return new BooleanIDT(result);

        } else if (expression instanceof BooleanOpNode) {
            BooleanOpNode boolNode = (BooleanOpNode) expression;

            // Evaluate the left side
            InterpreterDataType left = evaluate(locals, object, boolNode.left);

            boolean leftVal = false;
            if (left instanceof BooleanIDT) {
                leftVal = ((BooleanIDT) left).Value;
            }

            // Short-circuit evaluation for AND and OR
            if (boolNode.op == BooleanOpNode.BooleanOperations.and && !leftVal) {
                return new BooleanIDT(false);
            }
            if (boolNode.op == BooleanOpNode.BooleanOperations.or && leftVal) {
                return new BooleanIDT(true);
            }

            // Evaluate the right side
            InterpreterDataType right = evaluate(locals, object, boolNode.right);

            boolean rightVal = false;
            if (right instanceof BooleanIDT) {
                rightVal = ((BooleanIDT) right).Value;
            }

            // Apply the operation
            if (boolNode.op == BooleanOpNode.BooleanOperations.and) {
                return new BooleanIDT(leftVal && rightVal);
            } else {
                return new BooleanIDT(leftVal || rightVal);
            }

        } else if (expression instanceof NotOpNode) {
            NotOpNode notNode = (NotOpNode) expression;

            // Evaluate the expression
            InterpreterDataType expr = evaluate(locals, object, notNode.left);

            if (expr instanceof BooleanIDT) {
                return new BooleanIDT(!((BooleanIDT) expr).Value);
            }

            throw new RuntimeException("Cannot apply 'not' to non-boolean type");

        } else if (expression instanceof MethodCallExpressionNode) {
            MethodCallExpressionNode mcExpr = (MethodCallExpressionNode) expression;

            // Convert to a method call statement
            MethodCallStatementNode mcStmt = new MethodCallStatementNode();
            mcStmt.objectName = mcExpr.objectName;
            mcStmt.methodName = mcExpr.methodName;
            mcStmt.parameters = mcExpr.parameters;

            // Call the method
            List<InterpreterDataType> returnValues = findMethodForMethodCallAndRunIt(object, locals, mcStmt);

            // Return the first value, or null if none
            if (!returnValues.isEmpty()) {
                return returnValues.get(0);
            }

            throw new RuntimeException("Method did not return a value: " + mcExpr.methodName);

        } else if (expression instanceof NewNode) {
            NewNode newNode = (NewNode) expression;

            // Get the class
            Optional<ClassNode> classNodeOpt = getClassByName(newNode.className);
            if (classNodeOpt.isEmpty()) {
                throw new RuntimeException("Class not found: " + newNode.className);
            }

            // Create a new instance of the class
            ObjectIDT newObj = instantiateObject(classNodeOpt.get());

            // Convert the new expression to a method call for the constructor
            MethodCallStatementNode mcStmt = new MethodCallStatementNode();
            mcStmt.methodName = "construct";
            mcStmt.parameters = newNode.parameters;

            // Call the constructor
            findConstructorAndRunIt(object, locals, mcStmt, newObj);

            // Return the new object
            return newObj;
        }

        throw new RuntimeException("Unsupported expression type: " + expression.getClass().getSimpleName());
    }

    //              Utility Methods

    /**
     * Used when trying to find a match to a method call. Given a method declaration, does it match this methoc call?
     * We double check with the parameters, too, although in theory JUST checking the declaration to the call should be enough.
     *
     * Match names, parameter counts (both declared count vs method call and declared count vs value list), return counts.
     * If all of those match, consider the types (use TypeMatchToIDT).
     * If everything is OK, return true, else return false.
     * Note - if m is a built-in and isVariadic is true, skip all of the parameter validation.
     * @param m - the method declaration we are considering
     * @param mc - the method call we are trying to match
     * @param parameters - the parameter values for this method call
     * @return does this method match the method call?
     */
    private boolean doesMatch(MethodDeclarationNode m, MethodCallStatementNode mc, List<InterpreterDataType> parameters) {
        // Check if names match
        if (!m.name.equals(mc.methodName)) {
            return false;
        }

        // Skip parameter validation for variadic built-in methods
        if (m instanceof BuiltInMethodDeclarationNode && ((BuiltInMethodDeclarationNode) m).isVariadic) {
            return true;
        }

        // Check if parameter counts match
        if (m.parameters.size() != parameters.size()) {
            return false;
        }

        // Check if return counts match
        if (m.returns.size() != mc.returnValues.size()) {
            return false;
        }

        // Check parameter types
        for (int i = 0; i < parameters.size(); i++) {
            if (!typeMatchToIDT(m.parameters.get(i).type, parameters.get(i))) {
                return false;
            }
        }

        return true;
    }

    /**
     * Very similar to DoesMatch() except simpler - there are no return values, the name will always match.
     * @param c - a particular constructor
     * @param mc - the method call
     * @param parameters - the parameter values
     * @return does this constructor match the method call?
     */
    private boolean doesConstructorMatch(ConstructorNode c, MethodCallStatementNode mc, List<InterpreterDataType> parameters) {
        // Check if parameter counts match
        if (c.parameters.size() != parameters.size()) {
            return false;
        }

        // Check parameter types
        for (int i = 0; i < parameters.size(); i++) {
            if (!typeMatchToIDT(c.parameters.get(i).type, parameters.get(i))) {
                return false;
            }
        }

        return true;
    }

    /**
     * Used when we call a method to get the list of values for the parameters.
     *
     * for each parameter in the method call, call Evaluate() on the parameter to get an IDT and add it to a list
     * @param object - the current object
     * @param locals - the local variables
     * @param mc - a method call
     * @return the list of method values
     */
    private List<InterpreterDataType> getParameters(Optional<ObjectIDT> object, HashMap<String, InterpreterDataType> locals, MethodCallStatementNode mc) {
        List<InterpreterDataType> paramValues = new ArrayList<>();

        for (ExpressionNode param : mc.parameters) {
            paramValues.add(evaluate(locals, object, param));
        }

        return paramValues;
    }

    /**
     * Used when we have an IDT and we want to see if it matches a type definition
     * Commonly, when someone is making a function call - do the parameter values match the method declaration?
     *
     * If the IDT is a simple type (boolean, number, etc) - does the string type match the name of that IDT ("boolean", etc)
     * If the IDT is an object, check to see if the name matches OR the class has an interface that matches
     * If the IDT is a reference, check the inner (refered to) type
     * @param type the name of a data type (parameter to a method)
     * @param idt the IDT someone is trying to pass to this method
     * @return is this OK?
     */
    private boolean typeMatchToIDT(String type, InterpreterDataType idt) {
        if (type.equals("boolean") && idt instanceof BooleanIDT) {
            return true;
        } else if (type.equals("number") && idt instanceof NumberIDT) {
            return true;
        } else if (type.equals("string") && idt instanceof StringIDT) {
            return true;
        } else if (type.equals("character") && idt instanceof CharIDT) {
            return true;
        } else if (idt instanceof ObjectIDT) {
            ObjectIDT objIDT = (ObjectIDT) idt;

            // Direct class name match
            if (type.equals(objIDT.astNode.name)) {
                return true;
            }

            // Check interfaces
            for (String interfaceName : objIDT.astNode.interfaces) {
                if (type.equals(interfaceName)) {
                    return true;
                }
            }
        } else if (idt instanceof ReferenceIDT) {
            ReferenceIDT refIDT = (ReferenceIDT) idt;
            if (refIDT.refersTo.isPresent()) {
                return typeMatchToIDT(type, refIDT.refersTo.get());
            }
        }

        return false;
    }

    /**
     * Find a method in an object that is the right match for a method call (same name, parameters match, etc. Uses doesMatch() to do most of the work)
     *
     * Given a method call, we want to loop over the methods for that class, looking for a method that matches (use DoesMatch) or throw
     * @param object - an object that we want to find a method on
     * @param mc - the method call
     * @param parameters - the parameter value list
     * @return a method or throws an exception
     */
    private MethodDeclarationNode getMethodFromObject(ObjectIDT object, MethodCallStatementNode mc, List<InterpreterDataType> parameters) {
        for (MethodDeclarationNode method : object.astNode.methods) {
            if (doesMatch(method, mc, parameters)) {
                return method;
            }
        }

        throw new RuntimeException("Unable to resolve method call " + mc);
    }

    /**
     * Find a class, given the name. Just loops over the TranNode's classes member, matching by name.
     *
     * Loop over each class in the top node, comparing names to find a match.
     * @param name Name of the class to find
     * @return either a class node or empty if that class doesn't exist
     */
    private Optional<ClassNode> getClassByName(String name) {
        // Optimize by using the classMap
        ClassNode classNode = classMap.get(name);
        if (classNode != null) {
            return Optional.of(classNode);
        }

        // Fallback to searching the list
        for (ClassNode c : tranNode.Classes) {
            if (c.name.equals(name)) {
                return Optional.of(c);
            }
        }

        return Optional.empty();
    }

    /**
     * Given an execution environment (the current object, the current local variables), find a variable by name.
     *
     * @param name  - the variable that we are looking for
     * @param locals - the current method's local variables
     * @param object - the current object (so we can find members)
     * @return the IDT that we are looking for or throw an exception
     */
    private InterpreterDataType findVariable(String name, HashMap<String, InterpreterDataType> locals, Optional<ObjectIDT> object) {
        // Look in local variables first
        if (locals.containsKey(name)) {
            return locals.get(name);
        }

        // Then look in object members
        if (object.isPresent()) {
            if (object.get().members.containsKey(name)) {
                return object.get().members.get(name);
            }
        }

        // Special case for boolean constants
        if (name.equals("true")) {
            return new BooleanIDT(true);
        } else if (name.equals("false")) {
            return new BooleanIDT(false);
        }

        throw new RuntimeException("Unable to find variable " + name);
    }

    /**
     * Given a string (the type name), make an IDT for it.
     *
     * @param type The name of the type (string, number, boolean, character). Defaults to ReferenceIDT if not one of those.
     * @return an IDT with default values (0 for number, "" for string, false for boolean, ' ' for character)
     */
    private InterpreterDataType instantiate(String type) {
        switch (type.toLowerCase()) {
            case "number":
                return new NumberIDT(0);
            case "string":
                return new StringIDT("");
            case "boolean":
                return new BooleanIDT(false);
            case "character":
                return new CharIDT(' ');
            default:
                // It's a class type - instantiate as a reference
                Optional<ClassNode> classNode = getClassByName(type);
                if (classNode.isPresent()) {
                    ReferenceIDT ref = new ReferenceIDT();
                    ref.refersTo = Optional.empty();
                    return ref;
                } else {
                    throw new RuntimeException("Unknown type: " + type);
                }
        }
    }
}