# Lector

Lector de libros digitales para Android, nativo (Kotlin + Jetpack Compose).
Pensado para leer cómodo, guardar el progreso solo, y buscar libros gratis en Internet.

## Qué hace

- **Formatos:** EPUB, TXT, HTML y **PDF abierto siempre como texto** (extrae el texto del PDF; si es
  un PDF escaneado, lo reconoce con OCR en el propio móvil, sin conexión, y guarda el resultado).
- **Lectura cómoda:** 4 temas (blanco, sepia, gris noche, negro), tamaño de letra, 3 tipos de letra,
  interlineado, luz cálida para la noche, y pantalla siempre encendida al leer.
- **Progreso automático:** se guarda al instante en cada libro; la biblioteca te muestra «Seguir leyendo».
- **Diccionario al tocar una palabra:** toca cualquier palabra del texto y ves su definición.
  Funciona sin conexión. También hay una pestaña de diccionario con buscador y palabras guardadas.
- **Buscar libros en Internet:** busca a la vez en todas las fuentes (se pueden desactivar con los
  chips de la pestaña Buscar):
  - **Project Gutenberg** (API Gutendex): gratis y legal, descarga directa dentro de la app.
  - **LibGen** (mirrors tipo libgen.li: .li, .gl, .bz, .la, .vg): búsqueda integrada y descarga
    directa de EPUB, PDF y TXT.
  - **Anna's Archive** (annas-archive.gl, .pk, .gd): búsqueda integrada; descarga directa si el
    archivo está en LibGen y, si no, «Ver en web».
  - **Z-Library**: abre la búsqueda en el navegador (requiere cuenta Z-Library).
  Los libros en español aparecen primero y los duplicados (mismo md5) se muestran una sola vez.
  Si una fuente no responde se indica cuál. Los dominios de estas webs cambian a menudo: la lista
  de mirrors está en `discover/RemoteBooks.kt`. LibGen, Anna's Archive y Z-Library pueden contener
  obras con derechos de autor: úsalos bajo tu responsabilidad.
- **Tu ritmo:** velocidad de lectura, minutos por día, libros terminados y palabras guardadas.
  Sin rachas que presionen.

## Construir el APK

Requisitos: JDK 17+, Android SDK (plataforma 35, build-tools 35).

```bash
# Indica dónde está tu SDK:
echo "sdk.dir=/ruta/a/android-sdk" > local.properties

# Compila el APK de depuración (instalable):
gradle :app:assembleDebug
# Resultado: app/build/outputs/apk/debug/app-debug.apk
```

Instálalo en el móvil con «orígenes desconocidos» permitido, o con `adb install app-debug.apk`.

## Estructura

- `data/` — Room (libros, progreso, estadísticas, palabras) y ajustes (DataStore).
- `book/` — apertura de libros: EPUB, TXT/HTML, PDF (texto + OCR) → bloques de texto.
- `reader/` — pantalla de lectura, toque de palabra, hojas de ajustes/diccionario/índice.
- `library/`, `discover/`, `dict/`, `progress/` — las cuatro pestañas.
- `dictionary_es.json` (en `assets/`) — diccionario offline incluido.

## Próximos pasos

- Pasar página con botones de volumen y modo de paginación (además del desplazamiento).
- Lectura en voz alta (TTS).
- Más fuentes de búsqueda por OPDS (Standard Ebooks, Feedbooks, textos.info, Open Library).
- Resolver mirrors de Anna's Archive sin salir de la app.
- Diccionario español completo descargable y traducción.
- Marcadores y notas; exportar subrayados.
