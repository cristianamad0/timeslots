# Cómo publicar una versión en Maven Central

La publicación la hace GitHub Actions (`.github/workflows/release.yml`) cuando subes una etiqueta `vX.Y.Z`. Nunca guardes llaves ni tokens en el repositorio: van en los *secrets* de GitHub.

## Preparación (una sola vez)

1. **Namespace**: en [central.sonatype.com](https://central.sonatype.com) → *View Namespaces*, `io.github.cristianamad0` debe aparecer como *Verified*.
2. **Token de publicación**: *View Account* → *Generate User Token*. Te da un usuario y una contraseña (no son tu login).
3. **Llave GPG** para firmar, en tu computador:

   ```bash
   gpg --full-generate-key                 # RSA 4096, con tu nombre y correo, y una frase de paso
   gpg --list-secret-keys --keyid-format=long
   gpg --keyserver keyserver.ubuntu.com --send-keys <ID_DE_LA_LLAVE>
   gpg --armor --export-secret-keys <ID_DE_LA_LLAVE>   # copia todo el bloque
   ```

4. **Secrets del repositorio** (GitHub → *Settings* → *Secrets and variables* → *Actions* → *New repository secret*):

   | Nombre | Valor |
   | --- | --- |
   | `MAVEN_CENTRAL_USERNAME` | usuario del token del paso 2 |
   | `MAVEN_CENTRAL_PASSWORD` | contraseña del token del paso 2 |
   | `GPG_PRIVATE_KEY` | el bloque completo que exportaste en el paso 3 |
   | `GPG_PASSPHRASE` | la frase de paso de la llave |

## Publicar

1. Pon la versión en `pom.xml` (por ejemplo `0.1.0`) y anota los cambios en `CHANGELOG.md`.
2. Sube los cambios a `main` y espera a que el CI quede en verde.
3. Crea y sube la etiqueta:

   ```bash
   git tag v0.1.0
   git push origin v0.1.0
   ```

4. Cuando termine el workflow *Release*, entra a central.sonatype.com → *Deployments*, revisa el despliegue y pulsa **Publish**. A los pocos minutos queda en Maven Central.

Si prefieres que se publique sin revisión manual, cambia `central.autoPublish` a `true` en `pom.xml`.

Si el workflow *Release* no arranca al crear la etiqueta (a veces GitHub no lo dispara), entra a *Actions* → *Release* → *Run workflow*, elige la etiqueta en *Use workflow from* y dale *Run workflow*.

Una versión publicada en Maven Central no se puede borrar ni reemplazar: si algo sale mal, publica una versión nueva.
