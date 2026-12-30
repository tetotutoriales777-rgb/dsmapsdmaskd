# Bloody and Armors (Paper 26.4.1)

## Sacar el .jar
**Sin instalar nada (GitHub):**
1. Crea un repositorio en github.com y sube el contenido de esta carpeta.
2. Comprueba que se subió `.github/workflows/build.yml` (es una carpeta oculta; si falta, créalo con "Add file > Create new file" y pega su contenido).
3. Pestaña **Actions** > Compilar plugin > descarga el artefacto **BloodyAndArmors**.

**En tu PC:** con JDK 25 y Gradle instalados, ejecuta `gradle build`. El jar queda en `build/libs/`.

Pon el jar en `plugins/` y reinicia el servidor por completo (no uses /reload).
Pruébalo primero en una copia del mundo.

## Crafteo de la Lágrima Sangrienta (mesa de crafteo)
| | | |
|---|---|---|
| Fragmento Sanguinario | Block of Redstone | Fragmento Sanguinario |
| Block of Redstone | Ghast Tear | Block of Redstone |
| Fragmento Sanguinario | Block of Redstone | Fragmento Sanguinario |

Para mejorar: yunque, armadura a la izquierda y Lágrima a la derecha (cuesta 1 nivel).

## Armadura de vampiro
- Cada pieza roba 5% del daño que haces (20% con las 4, máximo 2 corazones por golpe).
- De noche: Speed I con 1 a 3 piezas, Speed II con las 4.

## Comandos
- `/bloody info`: cuándo es la próxima luna (todos)
- `/bloody start` / `stop`: forzar o cancelar la de hoy (op)
- `/bloody jefe`: invocar un Coloso durante la luna (op)
- `/bloody dar <fragmento|lagrima> [jugador] [cantidad]` (op)

## Ajustes
En `plugins/BloodyAndArmors/config.yml`. Con `muerte.modo: soltar` las cosas caen al suelo en vez de borrarse.

## Qué probar primero
`/bloody start` y revisa: cielo rojo, agua roja, spawns, jefe, muerte y yunque.
