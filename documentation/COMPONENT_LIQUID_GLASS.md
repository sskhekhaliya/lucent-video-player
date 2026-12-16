# Liquid Glass Optical Refraction Component (`COMPONENT_LIQUID_GLASS`)

The **Liquid Glass** component family brings true physics-inspired optical refraction (Snell's Law displacement simulation, directional specular highlights, and chromatic dispersion) to Lucent UI elements.

---

## 1. Optical Principles & Architecture

Based on physical light refraction models (such as those described in [kube.io Liquid Glass](https://kube.io/blog/liquid-glass-css-svg/)), this component replaces flat, frosted opacity with a multi-layered optical lens:

1. **Translucent Glass Body (`glassBackgroundOpacity: 0.12`)**:
   - 12% opacity optical body.
   - Top-down subtle gradient capturing ambient skylight at the upper lip and deepening towards the base.
2. **Directional Specular Rim (`glassSpecularOpacity: 0.60`)**:
   - Angled incident light reflection (~115° from top-left).
   - Intense 60% pure white specular apex reflection tapering down along the lateral rims.
3. **Inner Refraction Lip (Snell's Law Bevel)**:
   - Simulates physical light bending inward through the curved bevel edge.
   - An inverted gradient: dark light-absorption edge at the top rim and a secondary internal reflection catch along the bottom lip.
4. **Diffusion / Blur Level (`glassBlurLevel: 1.2`)**:
   - Optical diffusion factor applied to the backing layer on Android 12+ (API 31+ `RenderEffect`).
5. **Prismatic Dispersion Sheen**:
   - Faint chromatic violet dispersion (`#7C5CFC`) along the bottom curvature, creating crystalline vibrancy.
6. **Incognito Mode Awareness**:
   - In Incognito mode, automatically adapts to pure pitch-black AMOLED depth with a luminous Lucent Violet specular halo.

---

## 2. Component Suite

### 2.1 Core Drawable: `LiquidGlassDrawable`
- Path: `com.archos.mediacenter.video.ui.LiquidGlassDrawable`
- Can be set as the background on any standard Android `View`.
- Configurable via programmatic setters:
  - `setBackgroundOpacity(float)`
  - `setSpecularOpacity(float)`
  - `setBlurLevel(float)`
  - `setCornerRadius(float)`
  - `setBorderWidth(float)`
  - `setPrismEffect(boolean)`
  - `setDarkTheme(boolean)`

### 2.2 Reusable View Containers
- **`LiquidGlassLinearLayout`**: Drop-in replacement for `LinearLayout` (`com.archos.mediacenter.video.ui.LiquidGlassLinearLayout`).
- **`LiquidGlassFrameLayout`**: Drop-in replacement for `FrameLayout` (`com.archos.mediacenter.video.ui.LiquidGlassFrameLayout`).

### 2.3 XML Attributes (`attrs.xml`)
```xml
<declare-styleable name="LiquidGlassView">
    <attr name="glassBackgroundOpacity" format="float" />
    <attr name="glassSpecularOpacity" format="float" />
    <attr name="glassBlurLevel" format="float" />
    <attr name="glassCornerRadius" format="dimension" />
    <attr name="glassBorderWidth" format="dimension" />
    <attr name="glassPrismEffect" format="boolean" />
</declare-styleable>
```

---

## 3. Active Applications

### 3.1 Bottom Navigation Dock (`floating_nav_dock`)
- **Layout**: `Video/res/layout/glass_floating_dock.xml`
- **Configuration**:
  ```xml
  <com.archos.mediacenter.video.ui.LiquidGlassLinearLayout
      android:id="@+id/floating_nav_dock"
      android:layout_width="wrap_content"
      android:layout_height="56dp"
      android:orientation="horizontal"
      app:glassBackgroundOpacity="0.12"
      app:glassSpecularOpacity="0.60"
      app:glassBlurLevel="1.2"
      app:glassCornerRadius="999dp"
      app:glassBorderWidth="1.2dp"
      app:glassPrismEffect="true" ... />
  ```
- **Lifecycle Integration**: In `MainActivity.java`, `updateDockTabState(...)` invokes `mNavDock.refreshTheme(isDark)`, preserving the liquid glass settings across dark, light, and incognito mode switches.

---

## 🔗 Related Documentation
- [[HOME]]: Home screen architecture and top bars.
- [[WIDGET_HOME_TOP_HEADER_BAR]]: Home Top Header Bar specifications.
- [[README]]: Main documentation index.
