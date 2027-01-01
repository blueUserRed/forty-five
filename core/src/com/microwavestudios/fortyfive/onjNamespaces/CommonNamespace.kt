package com.microwavestudios.fortyfive.onjNamespaces

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.math.Interpolation
import com.microwavestudios.fortyfive.utils.SemVer
import com.microwavestudios.fortyfive.utils.Utils
import onj.builder.buildOnjObject
import onj.customization.Namespace.*
import onj.customization.OnjFunction.RegisterOnjFunction
import onj.customization.OnjFunction.RegisterOnjFunction.OnjFunctionType
import onj.value.*
import kotlin.reflect.KClass

@Suppress("unused") // values and functions are read via reflection
@OnjNamespace
object CommonNamespace {

    @OnjNamespaceDatatypes
    val datatypes: Map<String, KClass<*>> = mapOf(
        "Color" to OnjColor::class,
        "Interpolation" to OnjInterpolation::class,
    )

    @OnjNamespaceVariables
    val variables: Map<String, OnjValue> = mapOf(
        "interpolation" to buildOnjObject {
            "linear" with OnjInterpolation(Interpolation.linear)
            "swing" with OnjInterpolation(Interpolation.swing)
            "swing_in" with OnjInterpolation(Interpolation.swingIn)
            "swing_out" with OnjInterpolation(Interpolation.swingOut)
            "bounce" with OnjInterpolation(Interpolation.bounce)
            "bounce_in" with OnjInterpolation(Interpolation.bounceIn)
            "bounce_out" with OnjInterpolation(Interpolation.bounceOut)
            "elastic" with OnjInterpolation(Interpolation.elastic)
            "elastic_in" with OnjInterpolation(Interpolation.elasticIn)
            "elastic_out" with OnjInterpolation(Interpolation.elasticOut)
            "circle" with OnjInterpolation(Interpolation.circle)
            "circle_in" with OnjInterpolation(Interpolation.circleIn)
            "circle_out" with OnjInterpolation(Interpolation.circleOut)
            "exp5" with OnjInterpolation(Interpolation.exp5)
            "pow2" with OnjInterpolation(Interpolation.pow2)
            "pow2In" with OnjInterpolation(Interpolation.pow2In)
            "pow2InInverse" with OnjInterpolation(Interpolation.pow2InInverse)
            "pow4In" with OnjInterpolation(Interpolation.pow4In)
            "exp5In" with OnjInterpolation(Interpolation.exp5In)
            "exp10Out" with OnjInterpolation(Interpolation.exp10Out)
//            "pow2InInverse" with OnjInterpolation(Interpolation.pow4InInverse)
        }
    )

    @RegisterOnjFunction(schema = "params: [string]")
    fun color(s: OnjString): OnjColor = OnjColor(Color.valueOf(s.value))

    @RegisterOnjFunction(schema = "params: [string]")
    fun interpolation(s: OnjString): OnjInterpolation = OnjInterpolation(Utils.interpolationOrError(s.value))

    @RegisterOnjFunction("params: [string,string]", OnjFunctionType.OPERATOR)
    fun plus(s: OnjString, s2: OnjString): OnjString = OnjString(s.value + s2.value)

    @RegisterOnjFunction("params: [int,*]")
    fun repeat(amount: OnjInt, value: OnjValue): OnjArray = OnjArray(List(amount.value.toInt()) { value })

    @RegisterOnjFunction("params: [string]", type = OnjFunctionType.CONVERSION)
    fun semVer(str: OnjString): OnjObject = buildOnjObject {
        val semVer = SemVer.fromString(str.value)
        "major" with semVer.major
        "minor" with semVer.minor
        "patch" with semVer.patch
    }

    @RegisterOnjFunction("params: [{major: int, minor: int, patch: int}, string]")
    fun gameVersion(semVer: OnjObject, build: OnjString): OnjObject = buildOnjObject {
        "semVer" with semVer
        "build" with build
    }

}

/**
 * a color that was read from an onj file
 */
class OnjColor(
    override val value: Color
) : OnjValue() {


    override fun stringify(info: ToStringInformation) {
        info.builder.append(if (info.json) "'$value'" else "color('$value')")
    }

}

/**
 * an interpolation that was read from an onj file
 */
class OnjInterpolation(
    override val value: Interpolation
) : OnjValue() {


    override fun stringify(info: ToStringInformation) {
        info.builder.append("'--interpolation--'")
    }

}
