package z3.scala

// models the Z3_ast_kind enum
sealed abstract class Z3ASTKind

sealed abstract class Z3NumeralAST extends Z3ASTKind
case class Z3NumeralIntAST private[z3](value: Option[Int]) extends Z3NumeralAST
case class Z3NumeralRealAST private[z3](numerator: BigInt, denominator: BigInt) extends Z3NumeralAST
/** A floating point numeral with `ebits` bits of exponent and `sbits` bits of significand, given
  * by its IEEE 754 representation, or `None` for NaN, which has a single value in Z3 (as in
  * SMT-LIB) but several representations. */
case class Z3NumeralFPAST private[z3](ebits: Int, sbits: Int, ieeeBits: Option[BigInt]) extends Z3NumeralAST
case class Z3AppAST private[z3](decl: Z3FuncDecl, args: Seq[Z3AST]) extends Z3ASTKind
case class Z3VarAST private[z3](index:Int) extends Z3ASTKind
case class Z3QuantifierAST private[z3](forall: Boolean, vars: Seq[String], body: Z3AST) extends Z3ASTKind
case class Z3SortAST private[z3](sort: Z3Sort) extends Z3ASTKind
case class Z3FuncDeclAST private[z3](funcDecl: Z3FuncDecl) extends Z3ASTKind
case object Z3UnknownAST extends Z3ASTKind
