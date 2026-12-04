"""
Genera el logo de SiteLog (rascacielos en construcción con grúa torre) como vectores de Android:
  - drawable/ic_sitelog_logo.xml            logo fijo (Login, estados vacíos)
  - drawable/ic_sitelog_logo_animado.xml    mismo dibujo con los pisos ocultos y el gancho arriba
  - drawable/avd_logo_construccion.xml      animación: los pisos se levantan y la grúa baja la viga
  - drawable/ic_launcher_foreground.xml     ícono de la app (zona segura de 66 dp: escala 0,78 centrada)
  - drawable/ic_launcher_background.xml     fondo durazno del ícono
Viewport del logo: 96 x 96. Uso: python android/herramientas/generar_logo.py
"""
import os

RES = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), 'app', 'src', 'main', 'res', 'drawable')

PISOS = 8
ALTO_PISO = 7.0
SUELO = 86.0
X0, ANCHO = 30.0, 28.0


def piso(i):
    """Piso i (1 = planta baja): losa con tres ventanas recortadas (evenOdd). El último queda en obra."""
    base = SUELO - ALTO_PISO * (i - 1)
    tope = base - ALTO_PISO + 0.8
    if i == PISOS:
        # Último piso aún en estructura: dos columnas y la losa superior.
        return (f'M{X0},{tope}h3v{ALTO_PISO - 0.8}h-3z '
                f'M{X0 + ANCHO - 3},{tope}h3v{ALTO_PISO - 0.8}h-3z '
                f'M{X0 + 11},{tope + 2}h3v{ALTO_PISO - 2.8}h-3z '
                f'M{X0},{tope}h{ANCHO}v1.6h-{ANCHO}z')
    ventanas = ''.join(f'M{x},{tope + 1.6}h5v3.2h-5z' for x in (X0 + 3, X0 + 11.5, X0 + 20))
    return f'M{X0},{tope}h{ANCHO}v{ALTO_PISO - 0.8}h-{ANCHO}z{ventanas}'


def zigzag_mastil():
    puntos = ['M66,20']
    y, derecha = 20, True
    while y < SUELO - 2:
        y += 6
        puntos.append(f'L{70 if derecha else 66},{min(y, SUELO)}')
        derecha = not derecha
    return ''.join(puntos)


def cuerpo(c, oculto):
    """Dibujo completo. c: colores; oculto: pisos invisibles y gancho subido (estado inicial animado)."""
    alfa_piso = '0' if oculto else '1'
    pisos = '\n'.join(
        f'    <path android:name="piso_{i}" android:fillColor="{c["torre"]}" android:fillAlpha="{alfa_piso}"\n'
        f'        android:fillType="evenOdd" android:pathData="{piso(i)}" />'
        for i in range(1, PISOS + 1))
    gancho_y = '-9' if oculto else '0'
    return f'''    <!-- Suelo -->
    <path android:fillColor="{c["linea"]}" android:pathData="M10,{SUELO}h76v3h-76z" />
    <!-- Torre: un path por piso (se animan de abajo hacia arriba) -->
{pisos}
    <!-- Grúa torre: mástil, celosía, pluma, contrapluma, cabina y tirantes -->
    <group android:name="grua">
        <path android:fillColor="{c["grua"]}" android:pathData="M66,14h4v{SUELO - 14}h-4z" />
        <path android:strokeColor="{c["linea"]}" android:strokeWidth="0.8" android:pathData="{zigzag_mastil()}" />
        <path android:fillColor="{c["grua"]}" android:pathData="M22,12h58v3.5h-58z M66,12L68,5L70,12z" />
        <path android:strokeColor="{c["linea"]}" android:strokeWidth="0.7" android:pathData="M68,5L24,12 M68,5L79,12" />
        <path android:fillColor="{c["linea"]}" android:pathData="M73,15.5h7v5h-7z M61.5,15.5h4.5v4h-4.5z M36.5,15.5h4v2h-4z" />
    </group>
    <!-- Gancho con la viga (baja durante la animación) -->
    <group android:name="gancho" android:translateY="{gancho_y}">
        <path android:strokeColor="{c["linea"]}" android:strokeWidth="0.8" android:pathData="M38.5,17.5V22" />
        <path android:fillColor="{c["linea"]}" android:pathData="M36,22h5v3h-5z" />
        <path android:strokeColor="{c["linea"]}" android:strokeWidth="0.6" android:pathData="M38.5,25L32,27.2 M38.5,25L45,27.2" />
        <path android:fillColor="{c["grua"]}" android:pathData="M30.5,27.2h16v1.8h-16z" />
    </group>
'''


def vector(contenido, ancho_dp=96, viewport=96, envoltura=None):
    cuerpo_xml = contenido if envoltura is None else envoltura(contenido)
    return f'''<?xml version="1.0" encoding="utf-8"?>
<!-- Generado: rascacielos en construcción con grúa torre (logo de SiteLog). -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="{ancho_dp}dp"
    android:height="{ancho_dp}dp"
    android:viewportWidth="{viewport}"
    android:viewportHeight="{viewport}">
{cuerpo_xml}</vector>
'''


TEMA = {'torre': '@color/secondary', 'grua': '@color/accent_amber', 'linea': '@color/text_primary'}
FIJO_ICONO = {'torre': '#F28C5B', 'grua': '#F7C948', 'linea': '#1C1B1A'}


def escribir(nombre, texto):
    with open(os.path.join(RES, nombre), 'w', encoding='utf-8', newline='\n') as f:
        f.write(texto)
    print('ok', nombre)


escribir('ic_sitelog_logo.xml', vector(cuerpo(TEMA, oculto=False)))
escribir('ic_sitelog_logo_animado.xml', vector(cuerpo(TEMA, oculto=True)))

# Ícono adaptativo: 108 dp con el dibujo dentro de la zona segura central (66 dp) → escala 0,6875
escribir('ic_launcher_foreground.xml', vector(
    cuerpo(FIJO_ICONO, oculto=False), ancho_dp=108, viewport=108,
    envoltura=lambda c: ('    <group android:translateX="16.56" android:translateY="17.34" '
                         'android:scaleX="0.78" android:scaleY="0.78">\n'
                         + c.replace('\n    ', '\n        ') + '    </group>\n')))
escribir('ic_launcher_background.xml', '''<?xml version="1.0" encoding="utf-8"?>
<!-- Fondo del ícono: durazno de la paleta de SiteLog. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">
    <path android:fillColor="#FDEBDD" android:pathData="M0,0h108v108h-108z" />
</vector>
''')

# Animación: pisos de abajo hacia arriba (fundido + leve subida) y el gancho baja la viga.
DUR_PISO, PASO = 260, 190


def objetivo_piso(i):
    return f'''    <target android:name="piso_{i}">
        <aapt:attr name="android:animation">
            <objectAnimator
                android:duration="{DUR_PISO}"
                android:interpolator="@android:interpolator/decelerate_cubic"
                android:propertyName="fillAlpha"
                android:startOffset="{(i - 1) * PASO}"
                android:valueFrom="0"
                android:valueTo="1"
                android:valueType="floatType" />
        </aapt:attr>
    </target>
'''


fin_pisos = (PISOS - 1) * PASO + DUR_PISO
escribir('avd_logo_construccion.xml', f'''<?xml version="1.0" encoding="utf-8"?>
<!--
    Animación de bienvenida (generada): los {PISOS} pisos del rascacielos aparecen de abajo hacia arriba y,
    al final, la grúa baja la viga hasta el último piso. Duración total ≈ {fin_pisos + 200} ms, sin bucle.
-->
<animated-vector xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:aapt="http://schemas.android.com/aapt"
    android:drawable="@drawable/ic_sitelog_logo_animado">
{''.join(objetivo_piso(i) for i in range(1, PISOS + 1))}    <target android:name="gancho">
        <aapt:attr name="android:animation">
            <objectAnimator
                android:duration="900"
                android:interpolator="@android:interpolator/fast_out_slow_in"
                android:propertyName="translateY"
                android:startOffset="{fin_pisos - 700}"
                android:valueFrom="-9"
                android:valueTo="0"
                android:valueType="floatType" />
        </aapt:attr>
    </target>
</animated-vector>
''')
print('duracion_ms', fin_pisos + 200)
