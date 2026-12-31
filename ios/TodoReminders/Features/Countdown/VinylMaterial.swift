import SwiftUI
import UIKit

/// Vinyl Material（黑胶材质渲染器，iOS SwiftUI 版）：
/// 仅输入一个基础色号与可选用户图片，通过解耦的八层物理渲染生成：
/// OKLCH 自动配色、卡片面积光照、512px 无缝纸张纹理、程序化黑胶沟槽、
/// 静止双扇形反光、双层实体阴影、边缘厚度高光与 WCAG 4.5:1 自适应文字。
struct VinylMaterialConfig {
    var baseArgb: UInt32 = 0xFF353A24
    var lightAngle: Double = 225
    var textureStrength: Double = 0.15
    var reflectionStrength: Double = 1.0
    var shadowStrength: Double = 1.0
}

struct VinylRGB: Hashable {
    let r: Double
    let g: Double
    let b: Double

    init(r: Double, g: Double, b: Double) {
        self.r = min(max(r, 0), 1)
        self.g = min(max(g, 0), 1)
        self.b = min(max(b, 0), 1)
    }

    init(argb: UInt32) {
        self.r = Double((argb >> 16) & 0xFF) / 255.0
        self.g = Double((argb >> 8) & 0xFF) / 255.0
        self.b = Double(argb & 0xFF) / 255.0
    }

    var color: Color { Color(red: r, green: g, blue: b) }

    var argb: UInt32 {
        let rb = UInt32((r * 255.0).rounded()) & 0xFF
        let gb = UInt32((g * 255.0).rounded()) & 0xFF
        let bb = UInt32((b * 255.0).rounded()) & 0xFF
        return 0xFF00_0000 | (rb << 16) | (gb << 8) | bb
    }
}

struct VinylPalette: Hashable {
    let input: VinylRGB
    let base: VinylRGB
    let lit: VinylRGB
    let mid: VinylRGB
    let shadow: VinylRGB
    let highlight: VinylRGB
    let contactShadow: VinylRGB
    let isLightPaper: Bool
}

struct VinylTextColors {
    let primaryText: VinylRGB
    let titleText: VinylRGB
    let secondaryText: VinylRGB
    let isLight: Bool
    let scrimAlpha: Double
    let scrimColor: Color
}

enum VinylMaterialEngine {
    static let lightText = VinylRGB(argb: 0xFFF3F0E4)
    static let darkText = VinylRGB(argb: 0xFF24241F)

    private static func srgbToLinear(_ c: Double) -> Double {
        c <= 0.04045 ? c / 12.92 : pow((c + 0.055) / 1.055, 2.4)
    }

    private static func linearToSrgb(_ c: Double) -> Double {
        let v = min(max(c, 0), 1)
        return v <= 0.0031308 ? 12.92 * v : 1.055 * pow(v, 1.0 / 2.4) - 0.055
    }

    static func mixLinearRGB(_ a: VinylRGB, _ b: VinylRGB, _ t: Double) -> VinylRGB {
        let k = min(max(t, 0), 1)
        let rA = srgbToLinear(a.r), gA = srgbToLinear(a.g), bA = srgbToLinear(a.b)
        let rB = srgbToLinear(b.r), gB = srgbToLinear(b.g), bB = srgbToLinear(b.b)
        return VinylRGB(
            r: linearToSrgb(rA + (rB - rA) * k),
            g: linearToSrgb(gA + (gB - gA) * k),
            b: linearToSrgb(bA + (bB - bA) * k)
        )
    }

    static func colorToOKLCH(_ c: VinylRGB) -> (L: Double, C: Double, H: Double) {
        let r = srgbToLinear(c.r), g = srgbToLinear(c.g), b = srgbToLinear(c.b)
        let l = cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b)
        let m = cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b)
        let s = cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b)
        let L = 0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s
        let a = 1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s
        let bb = 0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s
        let C = hypot(a, bb)
        if C < 1e-5 { return (L, 0, 0) }
        var H = atan2(bb, a) * 180.0 / .pi
        if H < 0 { H += 360.0 }
        return (L, C, H)
    }

    private static func oklchToLinearRgb(L: Double, C: Double, H: Double) -> (Double, Double, Double) {
        let rad = H * .pi / 180.0
        let a = C * cos(rad), b = C * sin(rad)
        let l_ = L + 0.3963377774 * a + 0.2158037573 * b
        let m_ = L - 0.1055613458 * a - 0.0638541728 * b
        let s_ = L - 0.0894841775 * a - 1.2914855480 * b
        let l = l_ * l_ * l_, m = m_ * m_ * m_, s = s_ * s_ * s_
        return (
            +4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s,
            -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s,
            -0.0041960863 * l - 0.7034186147 * m + 1.7076147010 * s
        )
    }

    private static func inSrgbGamut(_ rgb: (Double, Double, Double)) -> Bool {
        let eps = -1e-4
        return rgb.0 >= eps && rgb.0 <= 1.0 - eps
            && rgb.1 >= eps && rgb.1 <= 1.0 - eps
            && rgb.2 >= eps && rgb.2 <= 1.0 - eps
    }

    static func gamutMappedOKLCH(L: Double, C: Double, H: Double) -> VinylRGB {
        if L <= 0 { return VinylRGB(r: 0, g: 0, b: 0) }
        if L >= 1 { return VinylRGB(r: 1, g: 1, b: 1) }
        var rgb = oklchToLinearRgb(L: L, C: C, H: H)
        if !inSrgbGamut(rgb) {
            var lo = 0.0, hi = C
            for _ in 0..<24 {
                let mid = (lo + hi) * 0.5
                if inSrgbGamut(oklchToLinearRgb(L: L, C: mid, H: H)) { lo = mid } else { hi = mid }
            }
            rgb = oklchToLinearRgb(L: L, C: lo, H: H)
        }
        return VinylRGB(r: linearToSrgb(rgb.0), g: linearToSrgb(rgb.1), b: linearToSrgb(rgb.2))
    }

    static func deriveColor(_ base: VinylRGB, deltaL: Double, chromaScale: Double) -> VinylRGB {
        let lch = colorToOKLCH(base)
        let baseL = min(max(lch.L, 0.16), 0.86)
        let offset = deltaL >= 0
            ? min(deltaL, (0.98 - baseL) * 0.75)
            : max(deltaL, -(baseL - 0.05) * 0.65)
        return gamutMappedOKLCH(L: baseL + offset, C: lch.C * chromaScale, H: lch.H)
    }

    static func derivePalette(_ baseArgb: UInt32) -> VinylPalette {
        let input = VinylRGB(argb: baseArgb)
        return VinylPalette(
            input: input,
            base: deriveColor(input, deltaL: 0, chromaScale: 1.00),
            lit: deriveColor(input, deltaL: +0.12, chromaScale: 1.05),
            mid: deriveColor(input, deltaL: +0.04, chromaScale: 1.00),
            shadow: deriveColor(input, deltaL: -0.055, chromaScale: 0.90),
            highlight: deriveColor(input, deltaL: +0.20, chromaScale: 0.65),
            contactShadow: deriveColor(input, deltaL: -0.13, chromaScale: 0.75),
            isLightPaper: false
        )
    }

    static func deriveSurfacePalette(_ baseArgb: UInt32) -> VinylPalette {
        let input = VinylRGB(argb: baseArgb)
        let lch = colorToOKLCH(input)
        if lch.L > 0.88 {
            func d(_ deltaL: Double, _ chromaScale: Double) -> VinylRGB {
                gamutMappedOKLCH(
                    L: min(max(lch.L + deltaL, 0.05), 0.996),
                    C: lch.C * chromaScale,
                    H: lch.H
                )
            }
            return VinylPalette(
                input: input,
                base: gamutMappedOKLCH(L: lch.L, C: lch.C, H: lch.H),
                lit: d(+0.022, 0.90),
                mid: d(+0.007, 1.00),
                shadow: d(-0.032, 1.05),
                highlight: d(+0.04, 0.50),
                contactShadow: d(-0.08, 0.85),
                isLightPaper: true
            )
        }
        return derivePalette(baseArgb)
    }

    static func lightCenterForAngle(_ lightAngle: Double) -> CGPoint {
        let a = ((lightAngle.truncatingRemainder(dividingBy: 360)) + 360).truncatingRemainder(dividingBy: 360)
        if abs(a - 225) < 0.01 { return CGPoint(x: 0.12, y: 0.10) }
        let rad = a * .pi / 180.0
        return CGPoint(
            x: min(max(0.5 + 0.5374 * cos(rad), 0.04), 0.96),
            y: min(max(0.5 + 0.5657 * sin(rad), 0.04), 0.96)
        )
    }

    private static func sampleCardBackground(
        _ palette: VinylPalette,
        xNorm: Double,
        yNorm: Double,
        lightCenter: CGPoint,
        aspect: Double = 270.0 / 470.0
    ) -> VinylRGB {
        let dx = (xNorm - Double(lightCenter.x)) * aspect
        let dy = yNorm - Double(lightCenter.y)
        let radius = hypot(aspect, 1.0) * 0.85
        let t = min(max(hypot(dx, dy) / radius, 0), 1)
        var col: VinylRGB
        if t <= 0.40 { col = mixLinearRGB(palette.lit, palette.mid, t / 0.40) }
        else if t <= 0.72 { col = mixLinearRGB(palette.mid, palette.base, (t - 0.40) / 0.32) }
        else { col = mixLinearRGB(palette.base, palette.shadow, (t - 0.72) / 0.28) }

        let edgeDist = hypot((xNorm - 0.5) / 0.44, (yNorm - 0.5) / 0.44)
        if edgeDist > 0.62 {
            let v = min(max((edgeDist - 0.62) / 0.38, 0), 1) * 0.06
            col = mixLinearRGB(col, VinylRGB(r: 0, g: 0, b: 0), v)
        }
        return col
    }

    private static func relativeLuminance(_ c: VinylRGB) -> Double {
        0.2126 * srgbToLinear(c.r) + 0.7152 * srgbToLinear(c.g) + 0.0722 * srgbToLinear(c.b)
    }

    static func contrastRatio(_ a: VinylRGB, _ b: VinylRGB) -> Double {
        let l1 = relativeLuminance(a), l2 = relativeLuminance(b)
        return (max(l1, l2) + 0.05) / (min(l1, l2) + 0.05)
    }

    private static func minimumContrast(_ fg: VinylRGB, _ bgColors: [VinylRGB]) -> Double {
        var minC = Double.greatestFiniteMagnitude
        for bg in bgColors { minC = min(minC, contrastRatio(fg, bg)) }
        return minC
    }

    static func computeTextColors(
        _ palette: VinylPalette,
        lightCenter: CGPoint,
        ys: [Double] = [0.68, 0.80, 0.91]
    ) -> VinylTextColors {
        let xs = [0.16, 0.50, 0.84]
        var textAreaColors: [VinylRGB] = []
        for y in ys {
            for x in xs {
                textAreaColors.append(sampleCardBackground(palette, xNorm: x, yNorm: y, lightCenter: lightCenter))
            }
        }
        var localBackground = sampleCardBackground(palette, xNorm: 0.50, yNorm: ys.last ?? 0.88, lightCenter: lightCenter)

        let primaryText = minimumContrast(lightText, textAreaColors) >= minimumContrast(darkText, textAreaColors)
            ? lightText : darkText
        let isLight = primaryText == lightText
        let scrimBase = VinylRGB(argb: isLight ? 0xFF0B0C0E : 0xFFF6F4EC)

        var effectiveColors = textAreaColors
        var scrimAlpha = 0.0
        if minimumContrast(primaryText, effectiveColors) < 4.5 {
            var a = 0.04
            while a <= 0.60 {
                let candidate = textAreaColors.map { mixLinearRGB($0, scrimBase, a) }
                if minimumContrast(primaryText, candidate) >= 4.5 {
                    scrimAlpha = a
                    effectiveColors = candidate
                    localBackground = mixLinearRGB(localBackground, scrimBase, a)
                    break
                }
                a += 0.04
            }
        }

        var mixRatio = 0.25
        var secondaryText = mixLinearRGB(primaryText, localBackground, mixRatio)
        while mixRatio > 0 && minimumContrast(secondaryText, effectiveColors) < 4.5 {
            mixRatio = max(0, mixRatio - 0.025)
            secondaryText = mixLinearRGB(primaryText, localBackground, mixRatio)
        }

        var titleText = mixLinearRGB(primaryText, localBackground, 0.08)
        if minimumContrast(titleText, effectiveColors) < 4.5 { titleText = primaryText }

        return VinylTextColors(
            primaryText: primaryText,
            titleText: titleText,
            secondaryText: secondaryText,
            isLight: isLight,
            scrimAlpha: scrimAlpha,
            scrimColor: scrimBase.color
        )
    }

    static func angularHighlight(angle: Double, center: Double, width: Double) -> Double {
        let distance = abs((((angle - center + 540.0).truncatingRemainder(dividingBy: 360.0)) + 360.0).truncatingRemainder(dividingBy: 360.0) - 180.0)
        let r = distance / width
        return exp(-0.5 * r * r)
    }

    static func reflectionIntensity(angle: Double, lightAngle: Double, strength: Double) -> Double {
        let opp = (lightAngle + 180.0).truncatingRemainder(dividingBy: 360.0)
        return strength * (
            0.20 * angularHighlight(angle: angle, center: lightAngle, width: 22.0) +
            0.13 * angularHighlight(angle: angle, center: opp, width: 28.0)
        )
    }
}

private enum VinylTextureCache {
    private static let lock = NSLock()
    private static var discCache: [UInt32: UIImage] = [:]
    private static var reflectionCache: [String: UIImage] = [:]

    private struct DeterministicRng {
        private var state: Int32
        init(seed: Int32) { self.state = seed }
        mutating func nextDouble() -> Double {
            state = state &+ 0x6D2B_79F5
            func ushr(_ v: Int32, _ n: UInt32) -> Int32 { Int32(bitPattern: UInt32(bitPattern: v) >> n) }
            var t = (state ^ ushr(state, 15)) &* (1 | state)
            t = (t &+ (t ^ ushr(t, 7)) &* (61 | t)) ^ t
            let u = UInt32(bitPattern: t ^ ushr(t, 14))
            return Double(u) / 4_294_967_296.0
        }
    }

    /// 512px 无缝灰度纸张纹理，1 texel ≈ 0.65pt，不随卡片尺寸等比放大。
    static let paperImage: UIImage = {
        let S = 512
        var rng = DeterministicRng(seed: 0x5649_4E59)

        func makeGrid(_ cell: Int) -> (Int, [Double]) {
            let n = S / cell
            let g = (0..<(n * n)).map { _ in rng.nextDouble() - 0.5 }
            return (n, g)
        }

        func sampleGrid(_ grid: (Int, [Double]), _ cell: Int, _ x: Int, _ y: Int) -> Double {
            let (n, g) = grid
            let fx = Double(x) / Double(cell)
            let fy = Double(y) / Double(cell)
            let x0 = Int(floor(fx)) % n
            let y0 = Int(floor(fy)) % n
            let x1 = (x0 + 1) % n
            let y1 = (y0 + 1) % n
            let tx = fx - floor(fx)
            let ty = fy - floor(fy)
            let ux = tx * tx * (3.0 - 2.0 * tx)
            let uy = ty * ty * (3.0 - 2.0 * ty)
            let v00 = g[y0 * n + x0], v10 = g[y0 * n + x1]
            let v01 = g[y1 * n + x0], v11 = g[y1 * n + x1]
            let a = v00 + (v10 - v00) * ux
            let b = v01 + (v11 - v01) * ux
            return a + (b - a) * uy
        }

        let g4 = makeGrid(4)
        let g8 = makeGrid(8)
        var bytes = [UInt8](repeating: 255, count: S * S * 4)

        for y in 0..<S {
            for x in 0..<S {
                let micro = ((rng.nextDouble() + rng.nextDouble() + rng.nextDouble()) / 3.0 - 0.5) * 180.0
                let fiber = (sampleGrid(g4, 4, x, y) * 0.65 + sampleGrid(g8, 8, x, y) * 0.35) * 76.0
                let v = UInt8(min(max((128.0 + micro + fiber).rounded(), 0), 255))
                let idx = (y * S + x) * 4
                bytes[idx] = v
                bytes[idx + 1] = v
                bytes[idx + 2] = v
                bytes[idx + 3] = 255
            }
        }

        let made: CGImage? = bytes.withUnsafeMutableBytes { buf -> CGImage? in
            guard let ctx = CGContext(
                data: buf.baseAddress,
                width: S,
                height: S,
                bitsPerComponent: 8,
                bytesPerRow: S * 4,
                space: CGColorSpaceCreateDeviceRGB(),
                bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue
            ) else { return nil }
            ctx.setLineCap(.round)
            for _ in 0..<420 {
                let x = rng.nextDouble() * Double(S)
                let y = rng.nextDouble() * Double(S)
                let len = 3.0 + rng.nextDouble() * 6.0
                let ang = rng.nextDouble() * .pi * 2.0
                let dx = cos(ang) * len
                let dy = sin(ang) * len
                let g: CGFloat = rng.nextDouble() > 0.5 ? 0xD2 / 255.0 : 0x32 / 255.0
                ctx.setStrokeColor(red: g, green: g, blue: g, alpha: 0.09)
                ctx.setLineWidth(0.7 + rng.nextDouble() * 0.7)
                for ox in stride(from: -S, through: S, by: S) {
                    for oy in stride(from: -S, through: S, by: S) {
                        ctx.move(to: CGPoint(x: x + Double(ox), y: y + Double(oy)))
                        ctx.addLine(to: CGPoint(x: x + Double(ox) + dx, y: y + Double(oy) + dy))
                        ctx.strokePath()
                    }
                }
            }
            return ctx.makeImage()
        }

        if let made {
            return UIImage(cgImage: made, scale: 1.0 / 0.65, orientation: .up)
        }
        return UIImage()
    }()

    static func discImage(lit: VinylRGB) -> UIImage {
        let key = lit.argb
        lock.lock()
        if let cached = discCache[key] {
            lock.unlock()
            return cached
        }
        lock.unlock()

        let scale: CGFloat = 4
        let size = Int(206 * scale)
        let c = CGFloat(size) * 0.5
        let R = CGFloat(size) * 0.5
        let rLabel = 0.38 * R
        let rEnd = 0.97 * R

        let bodyBase = VinylMaterialEngine.mixLinearRGB(VinylRGB(argb: 0xFF141414), lit, 0.04).color
        let bodyBright = VinylMaterialEngine.mixLinearRGB(VinylRGB(argb: 0xFF242424), lit, 0.045).color

        let format = UIGraphicsImageRendererFormat()
        format.scale = 1
        format.opaque = false
        let img = UIGraphicsImageRenderer(size: CGSize(width: size, height: size), format: format).image { rendererCtx in
            let cg = rendererCtx.cgContext
            let center = CGPoint(x: c, y: c)
            cg.addEllipse(in: CGRect(x: 0, y: 0, width: size, height: size))
            cg.clip()

            let colors = [
                UIColor(red: 0x0C / 255.0, green: 0x0C / 255.0, blue: 0x0C / 255.0, alpha: 1).cgColor,
                UIColor(bodyBase).cgColor,
                UIColor(bodyBright).cgColor,
                UIColor(bodyBase).cgColor,
                UIColor(bodyBase).cgColor,
                UIColor(red: 0x08 / 255.0, green: 0x08 / 255.0, blue: 0x08 / 255.0, alpha: 1).cgColor,
                UIColor(red: 0x08 / 255.0, green: 0x08 / 255.0, blue: 0x08 / 255.0, alpha: 1).cgColor,
            ] as CFArray
            let locs: [CGFloat] = [0, 0.39, 0.64, 0.86, 0.968, 0.985, 1.0]
            if let grad = CGGradient(colorsSpace: CGColorSpaceCreateDeviceRGB(), colors: colors, locations: locs) {
                cg.drawRadialGradient(grad, startCenter: center, startRadius: 0, endCenter: center, endRadius: R, options: [.drawsAfterEndLocation])
            }

            let spacing = 1.5 * scale
            let darkW = 0.5 * scale
            let lightW = 0.3 * scale
            var r = rLabel + 1.5 * scale
            cg.setLineWidth(darkW)
            while r <= rEnd {
                cg.setStrokeColor(red: 0x0C / 255.0, green: 0x0C / 255.0, blue: 0x0C / 255.0, alpha: 0.50)
                cg.setLineWidth(darkW)
                cg.strokeEllipse(in: CGRect(x: c - r, y: c - r, width: r * 2, height: r * 2))

                let rl = r + darkW
                cg.setStrokeColor(red: 0x33 / 255.0, green: 0x33 / 255.0, blue: 0x33 / 255.0, alpha: 0.15)
                cg.setLineWidth(lightW)
                cg.strokeEllipse(in: CGRect(x: c - rl, y: c - rl, width: rl * 2, height: rl * 2))
                r += spacing
            }

            let lipR = rLabel + 0.6 * scale
            cg.setStrokeColor(red: 0, green: 0, blue: 0, alpha: 0.65)
            cg.setLineWidth(1.4 * scale)
            cg.strokeEllipse(in: CGRect(x: c - lipR, y: c - lipR, width: lipR * 2, height: lipR * 2))
        }

        lock.lock()
        if discCache.count >= 16 { discCache.removeAll() }
        discCache[key] = img
        lock.unlock()
        return img
    }

    private static func smoothstep(_ e0: Double, _ e1: Double, _ x: Double) -> Double {
        let t = min(max((x - e0) / (e1 - e0), 0), 1)
        return t * t * (3.0 - 2.0 * t)
    }

    static func reflectionImage(highlight: VinylRGB, lightAngle: Double, reflectionStrength: Double) -> UIImage {
        let reflectionColor = VinylMaterialEngine.mixLinearRGB(VinylRGB(argb: 0xFFFFF8E9), highlight, 0.15)
        let key = "\(reflectionColor.argb)|\(lightAngle)|\(reflectionStrength)"
        lock.lock()
        if let cached = reflectionCache[key] {
            lock.unlock()
            return cached
        }
        lock.unlock()

        let size = 512
        let c = Double(size) * 0.5
        let R = Double(size) * 0.5
        let rInner = 0.38 * R
        let rOuter = 0.982 * R

        let lut = (0..<3600).map { i in
            VinylMaterialEngine.reflectionIntensity(angle: Double(i) * 0.1, lightAngle: lightAngle, strength: reflectionStrength)
        }

        let rr = UInt8((reflectionColor.argb >> 16) & 0xFF)
        let rg = UInt8((reflectionColor.argb >> 8) & 0xFF)
        let rb = UInt8(reflectionColor.argb & 0xFF)

        var bytes = [UInt8](repeating: 0, count: size * size * 4)
        for y in 0..<size {
            let dy = Double(y) + 0.5 - c
            let rowOff = y * size
            for x in 0..<size {
                let dx = Double(x) + 0.5 - c
                let r = hypot(dx, dy)
                if r < rInner || r > rOuter { continue }

                var deg = atan2(dy, dx) * 180.0 / .pi
                if deg < 0 { deg += 360.0 }
                let idxLut = min(max(Int(deg * 10.0), 0), 3599)
                let intensity = lut[idxLut]

                let rNorm = (r - rInner) / (rOuter - rInner)
                let edgeFade = smoothstep(0, 0.05, rNorm) * (1.0 - smoothstep(0.92, 1.0, rNorm))
                let bandGain = 0.92 + 0.12 * sin(rNorm * .pi)
                let alpha = min(max(intensity * edgeFade * bandGain, 0), 1)
                if alpha > 0.002 {
                    let p = (rowOff + x) * 4
                    bytes[p] = UInt8(Double(rr) * alpha)
                    bytes[p + 1] = UInt8(Double(rg) * alpha)
                    bytes[p + 2] = UInt8(Double(rb) * alpha)
                    bytes[p + 3] = UInt8((alpha * 255.0).rounded())
                }
            }
        }

        let baseCg: CGImage? = bytes.withUnsafeMutableBytes { buf -> CGImage? in
            guard let ctx = CGContext(
                data: buf.baseAddress,
                width: size,
                height: size,
                bitsPerComponent: 8,
                bytesPerRow: size * 4,
                space: CGColorSpaceCreateDeviceRGB(),
                bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue
            ) else { return nil }

            let edgeThick = Double(size) * 0.004
            let rimRadius = R - edgeThick * 0.5
            let lightRad = lightAngle * .pi / 180.0
            let strongA = CGFloat(min(max(0.40 * reflectionStrength, 0), 0.65))
            let midA = CGFloat(min(max(0.12 * reflectionStrength, 0), 0.25))
            let rF = CGFloat(rr) / 255.0, gF = CGFloat(rg) / 255.0, bF = CGFloat(rb) / 255.0
            let gradColors = [
                UIColor(red: rF, green: gF, blue: bF, alpha: strongA).cgColor,
                UIColor(red: rF, green: gF, blue: bF, alpha: midA).cgColor,
                UIColor(red: 1, green: 1, blue: 1, alpha: 0).cgColor,
            ] as CFArray
            let gradLocs: [CGFloat] = [0, 0.38, 0.62]
            if let grad = CGGradient(colorsSpace: CGColorSpaceCreateDeviceRGB(), colors: gradColors, locations: gradLocs) {
                let startAngle = CGFloat((lightAngle - 55.0) * .pi / 180.0)
                let endAngle = CGFloat((lightAngle + 65.0) * .pi / 180.0)
                ctx.addArc(center: CGPoint(x: c, y: c), radius: CGFloat(rimRadius), startAngle: startAngle, endAngle: endAngle, clockwise: false)
                ctx.setLineWidth(CGFloat(max(1.2, edgeThick)))
                ctx.setLineCap(.round)
                ctx.replacePathWithStrokedPath()
                ctx.clip()
                ctx.drawLinearGradient(
                    grad,
                    start: CGPoint(x: c + cos(lightRad) * R, y: c + sin(lightRad) * R),
                    end: CGPoint(x: c - cos(lightRad) * R, y: c - sin(lightRad) * R),
                    options: []
                )
            }
            return ctx.makeImage()
        }

        let img = baseCg.map { UIImage(cgImage: $0, scale: 1, orientation: .up) } ?? UIImage()
        lock.lock()
        if reflectionCache.count >= 16 { reflectionCache.removeAll() }
        reflectionCache[key] = img
        lock.unlock()
        return img
    }
}

/// 统一的卡片物理表面渲染（共享 OKLCH 配色、面积光源、512px 无缝纸张纹理与边缘微高光）。
struct MaterialSurfaceBackdrop: View {
    let baseArgb: UInt32
    var lightAngle: Double = 225
    var textureStrength: Double? = nil
    var vignetteAlpha: Double? = nil
    var rim: Bool = true
    var preserveLightPaper: Bool = true

    var body: some View {
        let palette = preserveLightPaper
            ? VinylMaterialEngine.deriveSurfacePalette(baseArgb)
            : VinylMaterialEngine.derivePalette(baseArgb)
        let light = VinylMaterialEngine.lightCenterForAngle(lightAngle)
        let texStrength = textureStrength ?? (palette.isLightPaper ? 0.12 : 0.15)
        let vigAlpha = vignetteAlpha ?? (palette.isLightPaper ? 0.04 : 0.06)
        let contactTint = palette.isLightPaper
            ? palette.contactShadow
            : VinylMaterialEngine.mixLinearRGB(VinylRGB(argb: 0xFF080808), palette.contactShadow, 0.55)

        GeometryReader { geo in
            let w = geo.size.width, h = geo.size.height
            ZStack {
                RadialGradient(
                    stops: [
                        .init(color: palette.lit.color, location: 0),
                        .init(color: palette.mid.color, location: 0.40),
                        .init(color: palette.base.color, location: 0.72),
                        .init(color: palette.shadow.color, location: 1),
                    ],
                    center: UnitPoint(x: light.x, y: light.y),
                    startRadius: 0,
                    endRadius: max(hypot(w, h) * 0.85, 1)
                )
                if vigAlpha > 0 {
                    RadialGradient(
                        stops: [
                            .init(color: .clear, location: 0),
                            .init(color: .clear, location: 0.62),
                            .init(color: .black.opacity(vigAlpha), location: 1),
                        ],
                        center: .center,
                        startRadius: 0,
                        endRadius: max(max(w, h) * 0.62, 1)
                    )
                }
                if texStrength > 0 {
                    Image(uiImage: VinylTextureCache.paperImage)
                        .resizable(resizingMode: .tile)
                        .opacity(min(max(texStrength, 0), 1))
                        .blendMode(.softLight)
                }
                if rim {
                    let hiA = palette.isLightPaper ? 0.45 : 0.24
                    let hiSideA = palette.isLightPaper ? 0.25 : 0.14
                    let loA = palette.isLightPaper ? 0.10 : 0.18
                    VStack(spacing: 0) {
                        palette.highlight.color.opacity(hiA).frame(height: 1)
                        Spacer(minLength: 0)
                        contactTint.color.opacity(loA).frame(height: 1)
                    }
                    HStack(spacing: 0) {
                        palette.highlight.color.opacity(hiSideA).frame(width: 1)
                        Spacer(minLength: 0)
                    }
                }
            }
            .compositingGroup()
        }
        .allowsHitTesting(false)
    }
}

struct VinylMaterialCard<NumberContent: View>: View {
    let d: CountdownStyleData
    let config: VinylMaterialConfig
    let photo: UIImage?
    @ViewBuilder let numberContent: (_ primaryText: Color, _ isLightText: Bool, _ u: CGFloat) -> NumberContent

    var body: some View {
        let palette = VinylMaterialEngine.derivePalette(config.baseArgb)
        let light = VinylMaterialEngine.lightCenterForAngle(config.lightAngle)
        let textColors = VinylMaterialEngine.computeTextColors(palette, lightCenter: light)
        let contactTint = VinylMaterialEngine.mixLinearRGB(VinylRGB(argb: 0xFF080808), palette.contactShadow, 0.55)
        let labelL = VinylMaterialEngine.colorToOKLCH(palette.input).L
        let labelBg = VinylMaterialEngine.deriveColor(palette.input, deltaL: labelL < 0.48 ? +0.20 : 0, chromaScale: 1.0)
        let discImg = VinylTextureCache.discImage(lit: palette.lit)
        let reflectionImg = VinylTextureCache.reflectionImage(
            highlight: palette.highlight,
            lightAngle: config.lightAngle,
            reflectionStrength: config.reflectionStrength
        )

        GeometryReader { geo in
            let u = min(geo.size.width / 270, geo.size.height / 470)
            let side = 206 * u
            let shadowColor = textColors.isLight ? Color.black.opacity(0.16) : Color.white.opacity(0.16)
            let shadowOffset = CGFloat(textColors.isLight ? 0.65 : 0.5) * u
            let shadowRadius = CGFloat(textColors.isLight ? 1.1 : 0.9) * u
            let dateLine = [d.dateLine, d.yearLine].filter { !$0.isEmpty }.joined(separator: " · ")

            ZStack {
                MaterialSurfaceBackdrop(
                    baseArgb: config.baseArgb,
                    lightAngle: config.lightAngle,
                    textureStrength: config.textureStrength,
                    vignetteAlpha: 0.06,
                    rim: true,
                    preserveLightPaper: false
                )
                if textColors.scrimAlpha > 0 {
                    LinearGradient(
                        stops: [
                            .init(color: .clear, location: 0.48),
                            .init(color: textColors.scrimColor.opacity(textColors.scrimAlpha * 0.62), location: 0.66),
                            .init(color: textColors.scrimColor.opacity(textColors.scrimAlpha), location: 0.90),
                        ],
                        startPoint: .top,
                        endPoint: .bottom
                    )
                    .allowsHitTesting(false)
                }

                VStack(spacing: 0) {
                    ZStack {
                        // 第 4 层：静止双层阴影（环境阴影 + 接触阴影）
                        Circle()
                            .fill(Color(red: 0x08 / 255.0, green: 0x08 / 255.0, blue: 0x0A / 255.0).opacity(0.30 * config.shadowStrength))
                            .offset(x: side * 0.012, y: side * 0.025)
                            .blur(radius: side * 0.04)
                        Circle()
                            .fill(contactTint.color.opacity(0.45 * config.shadowStrength))
                            .offset(x: side * 0.003, y: side * 0.005)
                            .blur(radius: side * 0.006)

                        // 第 5 层：旋转的黑胶主体、沟槽、中心图片标贴与唱孔（不显示中心标题）
                        TimelineView(.animation(minimumInterval: 1.0 / 30)) { context in
                            let angle = context.date.timeIntervalSinceReferenceDate.truncatingRemainder(dividingBy: 12) / 12 * 360
                            ZStack {
                                Image(uiImage: discImg)
                                    .resizable()
                                    .clipShape(Circle())
                                ZStack {
                                    labelBg.color
                                    if let photo {
                                        Color.clear
                                            .overlay { Image(uiImage: photo).resizable().scaledToFill() }
                                            .clipped()
                                    }
                                    Circle().stroke(.black.opacity(0.35), lineWidth: 0.8 * u)
                                }
                                .frame(width: side * 0.38, height: side * 0.38)
                                .clipShape(Circle())

                                Circle()
                                    .fill(Color(red: 0x0A / 255.0, green: 0x0A / 255.0, blue: 0x0C / 255.0))
                                    .overlay(Circle().stroke(.white.opacity(0.12), lineWidth: 0.5 * u))
                                    .frame(width: 7.5 * u, height: 7.5 * u)
                            }
                            .rotationEffect(.degrees(angle))
                        }

                        // 第 6–7 层：静止双扇形反光与边缘厚度高光
                        Image(uiImage: reflectionImg)
                            .resizable()
                            .clipShape(Circle())
                            .allowsHitTesting(false)
                    }
                    .frame(width: side, height: side)

                    Spacer(minLength: 0)

                    // 第 8 层：位于纹理层之上的自适应文字
                    Text(d.title)
                        .font(.system(size: 19 * u, weight: .semibold))
                        .foregroundStyle(textColors.titleText.color)
                        .multilineTextAlignment(.center)
                        .lineLimit(2)
                        .shadow(color: shadowColor, radius: shadowRadius, x: 0, y: shadowOffset)

                    numberContent(textColors.primaryText.color, textColors.isLight, u)
                        .padding(.top, 2 * u)

                    if !dateLine.isEmpty {
                        Text(dateLine)
                            .font(.system(size: 12.5 * u))
                            .foregroundStyle(textColors.secondaryText.color)
                            .shadow(color: shadowColor, radius: shadowRadius, x: 0, y: shadowOffset)
                            .padding(.top, 4 * u)
                    }
                }
                .padding(.horizontal, 18 * u)
                .padding(.vertical, 26 * u)
            }
            .frame(width: geo.size.width, height: geo.size.height)
        }
    }
}
