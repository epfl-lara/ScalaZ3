package z3.scala

import org.scalatest.funsuite.AnyFunSuite
import org.scalatest.matchers.should.Matchers

class FloatingPoint extends AnyFunSuite with Matchers {

  def double(z3: Z3Context, d: Double): Z3AST =
    z3.mkFPFromIEEEBits(BigInt(java.lang.Double.doubleToRawLongBits(d)) & ((BigInt(1) << 64) - 1), z3.mkFPSort(11, 53))

  def valueOf(z3: Z3Context, model: Z3Model, ast: Z3AST): Z3ASTKind =
    z3.getASTKind(model.eval(ast).get)

  test("Sorts") {
    val z3 = new Z3Context()
    val ds = z3.mkFPSort(11, 53)
    z3.isFPSort(ds) should be (true)
    z3.isFPSort(z3.mkIntSort()) should be (false)
    z3.isFPRoundingModeSort(z3.mkFPRoundingModeSort()) should be (true)
    (z3.getFPEbits(ds), z3.getFPSbits(ds)) should equal ((11, 53))
  }

  test("Every double is NaN or IEEE-equal to itself") {
    val z3 = new Z3Context()
    val x = z3.mkFreshConst("x", z3.mkFPSort(11, 53))
    val solver = z3.mkSolver()
    solver.assertCnstr(z3.mkNot(z3.mkOr(z3.mkFPIsNaN(x), z3.mkFPEq(x, x))))
    solver.check() should equal (Some(false))
  }

  test("NaN models") {
    val z3 = new Z3Context("MODEL" -> true)
    val x = z3.mkFreshConst("x", z3.mkFPSort(11, 53))
    val solver = z3.mkSolver()
    solver.assertCnstr(z3.mkNot(z3.mkFPEq(x, x)))
    val (result, model) = solver.checkAndGetModel()
    result should equal (Some(true))
    valueOf(z3, model, x) should equal (Z3NumeralFPAST(11, 53, None))
  }

  test("Numerals are read with all their bits") {
    val z3 = new Z3Context("MODEL" -> true)
    val ds = z3.mkFPSort(11, 53)
    val x = z3.mkFreshConst("x", ds)
    val solver = z3.mkSolver()
    // the largest negative subnormal
    solver.assertCnstr(z3.mkFPIsSubnormal(x))
    solver.assertCnstr(z3.mkFPIsNegative(x))
    solver.assertCnstr(z3.mkFPGE(x, double(z3, -java.lang.Double.MIN_VALUE)))
    val (result, model) = solver.checkAndGetModel()
    result should equal (Some(true))
    valueOf(z3, model, x) should equal (Z3NumeralFPAST(11, 53, Some((BigInt(1) << 63) + 1)))

    for (d <- Seq(0.0, -0.0, 1.5, -2.25e-300, Double.PositiveInfinity, Double.NegativeInfinity)) {
      z3.getASTKind(z3.simplifyAst(double(z3, d))) should equal (
        Z3NumeralFPAST(11, 53, Some(BigInt(java.lang.Double.doubleToRawLongBits(d)) & ((BigInt(1) << 64) - 1))))
    }
  }

  test("Arithmetic and rounding") {
    val z3 = new Z3Context("MODEL" -> true)
    val ds = z3.mkFPSort(11, 53)
    val rne = z3.mkFPRoundNearestTiesToEven()
    val x = z3.mkFreshConst("x", ds)
    val solver = z3.mkSolver()
    solver.assertCnstr(z3.mkEq(x, z3.mkFPAdd(rne, double(z3, 0.1), double(z3, 0.2))))
    val (result, model) = solver.checkAndGetModel()
    result should equal (Some(true))
    valueOf(z3, model, x) should equal (Z3NumeralFPAST(11, 53, Some(BigInt(java.lang.Double.doubleToRawLongBits(0.1 + 0.2)))))

    def value(ast: Z3AST): Z3ASTKind = z3.getASTKind(z3.simplifyAst(ast))
    def same(ast: Z3AST, d: Double): Unit = value(ast) should equal (value(double(z3, d)))
    same(z3.mkFPRoundToIntegral(z3.mkFPRoundTowardNegative(), double(z3, -1.5)), -2.0)
    same(z3.mkFPRoundToIntegral(z3.mkFPRoundTowardPositive(), double(z3, -1.5)), -1.0)
    same(z3.mkFPRoundToIntegral(z3.mkFPRoundTowardZero(), double(z3, -1.5)), -1.0)
    same(z3.mkFPRoundToIntegral(z3.mkFPRoundNearestTiesToAway(), double(z3, 2.5)), 3.0)
    same(z3.mkFPRoundToIntegral(rne, double(z3, 2.5)), 2.0)
    same(z3.mkFPFma(rne, double(z3, 2.0), double(z3, 3.0), double(z3, 1.0)), 7.0)
    same(z3.mkFPSqrt(rne, double(z3, 2.0)), math.sqrt(2.0))
    same(z3.mkFPNeg(z3.mkFPAbs(double(z3, -3.0))), -3.0)
    same(z3.mkFPToFP(rne, z3.mkFPFromSignedBV(rne, z3.mkNumeral("-3", z3.mkBVSort(32)), z3.mkFPSort(8, 24)), ds), -3.0)
    same(z3.mkFPFromUnsignedBV(rne, z3.mkNumeral("255", z3.mkBVSort(8)), ds), 255.0)
    same(z3.mkFPFromBV(z3.mkNumeral(java.lang.Double.doubleToRawLongBits(1.25).toString, z3.mkBVSort(64)), ds), 1.25)
    value(z3.mkFPToSignedBV(rne, double(z3, -7.0), 8)) should equal (Z3NumeralIntAST(Some(249)))
    value(z3.mkFPToReal(double(z3, 0.5))) should equal (Z3NumeralRealAST(1, 2))
    value(z3.mkFPIsInfinite(z3.mkFPDiv(rne, double(z3, 1.0), z3.mkFPZero(ds, true)))) should be (a[Z3AppAST])
    z3.getBoolValue(z3.simplifyAst(z3.mkFPLT(z3.mkFPInf(ds, true), z3.mkFPZero(ds, false)))) should equal (Some(true))
    z3.getBoolValue(z3.simplifyAst(z3.mkFPIsNaN(z3.mkFPNaN(ds)))) should equal (Some(true))
  }

  test("Rounding mode models") {
    val z3 = new Z3Context("MODEL" -> true)
    val ds = z3.mkFPSort(11, 53)
    val rm = z3.mkFreshConst("rm", z3.mkFPRoundingModeSort())
    val solver = z3.mkSolver()
    // only rounding toward positive rounds 0.5 to 1
    solver.assertCnstr(z3.mkFPEq(z3.mkFPRoundToIntegral(rm, double(z3, 0.5)), double(z3, 1.0)))
    solver.assertCnstr(z3.mkNot(z3.mkEq(rm, z3.mkFPRoundNearestTiesToAway())))
    val (result, model) = solver.checkAndGetModel()
    result should equal (Some(true))
    valueOf(z3, model, rm) match {
      case Z3AppAST(decl, Seq()) => z3.getDeclKind(decl) should equal (OpFPARmTowardPositive)
      case other => fail(s"Unexpected rounding mode $other")
    }
  }
}
