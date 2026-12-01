# Swarm Skin (Forge 1.16.5)

Tu cuerpo se deshace en un enjambre de voxeles hechos con los pixeles de tu skin.
Mod original inspirado en la idea de Skin Deep (no usa su codigo ni sus assets).

## Controles (se pueden cambiar en Opciones > Controles > Swarm Skin)
- V: activar / desactivar el enjambre (tambien te devuelve a enjambre desde bloque, mob o slime)
- Agacharse (shift): te juntas en un cubo de 0.9 bloques (cabes por huecos de 1x1)
- J: apuntar la transferencia (fantasma azul), J otra vez: ir. Clic izquierdo cancela. Alcance 50 bloques
- G: modo slime trepador (pegarte a paredes; W/salto sube, shift baja)
- B: disfrazarte del bloque que lleves en la mano (inmovil). B otra vez o V para volver
- Clic derecho a un mob: te conviertes en ese mob (hitbox incluida)
- Caminar contra barrotes, vallas, puertas, trampillas... los atraviesas
- Caidas: dano a la mitad y nunca te matan (siempre queda medio corazon); salpicas en voxeles al aterrizar

## Como compilarlo
1. Instala JDK 8 (Temurin 8).
2. Descarga el MDK de Forge 1.16.5 (36.2.39) en files.minecraftforge.net y descomprimelo.
3. En esa carpeta borra `src/` y `build.gradle`, y copia aqui `src/`, `build.gradle` y `gradle.properties` de este zip.
4. Ejecuta `gradlew build` (Windows) o `./gradlew build`. El jar queda en `build/libs/`.
5. Para probarlo directo: `gradlew runClient`.
6. Copia el jar a la carpeta `mods` de tu Minecraft 1.16.5 con Forge.

## Servidor
- Con el mod en el servidor: todos los jugadores con el mod se ven transformados, y funcionan transferencia, atravesar, slime, hitboxes y dano de caida.
- Con el mod solo en el cliente: solo tu ves tus transformaciones (sin hitboxes ni habilidades de servidor).
- En un servidor dedicado, si usas el slime, pon `allow-flight=true` en server.properties.

## No incluido
Convertirse en charco de agua, barco en el agua, armadura/objetos en el enjambre, brazo en primera persona, trepar techos.

## Si no compila
Esta version se escribio sin poder compilarla. Algunos nombres de metodos de los mappings oficiales pueden diferir ligeramente; pega el error y se corrige.

## Compilar sin instalar nada (GitHub)
1. Crea un repositorio en github.com y sube todo el contenido de esta carpeta (incluida `.github`).
2. Ve a la pestana Actions, abre el ultimo "Build mod" y espera a que termine.
3. Abajo, en Artifacts, descarga `swarmskin-jar`: dentro esta el .jar para tu carpeta `mods`.
