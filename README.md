# The Forge MC

Plugin de minería, recolección y forja de minerales combinables para Paper/Purpur, pensado para Java y Bedrock (Geyser/Floodgate).

> Estado: **Fase 3** (yacimientos temporales y minería).

## Comandos
| Comando | Permiso | Descripción |
|---|---|---|
| `/tf help` | `theforgemc.use` | Ayuda |
| `/tf info` | `theforgemc.use` | Estado del plugin |
| `/tf reload` | `theforgemc.admin` | Recarga config, mensajes y minerales |
| `/tf give <jugador> <mineral> [cantidad] [multiplicador]` | `theforgemc.admin` | Entrega minerales |
| `/tf minerals [rareza] [página]` | `theforgemc.admin` | Lista el catálogo |

| `/tf givepick <jugador> <nivel>` | `theforgemc.admin` | Entrega un pico de The Forge |
| `/tf deposit spawn <familia> [rareza]` | `theforgemc.admin` | Crea un yacimiento en el bloque que miras (pruebas) |
| `/tf deposit clear` / `info` | `theforgemc.admin` | Quita todos los yacimientos / lista familias |

## Yacimientos
Aparecen al minar bloques normales (piedra, pizarra...), duran unos minutos y vuelven a su bloque original si nadie los extrae.
Se configuran en `ores/*.yml`, `pickaxes.yml` y las secciones `deposits`, `mining` y `visuals` de `config.yml`.

## Minerales
Se definen en `plugins/TheForgeMC/minerals/*.yml` (ver comentarios en `common.yml`). Se pueden añadir sin recompilar y recargar con `/tf reload`.

## Requisitos
- Paper o Purpur en la versión configurada en `gradle.properties`.
- Opcional: Floodgate/Geyser (Bedrock), WorldGuard, PlaceholderAPI.
- Sin resource pack ni base de datos externa (SQLite local).

## Compilar
GitHub Actions compila en cada push: el `.jar` queda en **Actions → Build → Artifacts**.
