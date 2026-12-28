<h1 align="center">
  <a href="docs/images/banner-light.svg#gh-light-mode-only"><picture>
    <source media="(max-width: 600px)" srcset="docs/images/banner-narrow-light.svg">
    <img src="docs/images/banner-light.svg" alt="jobs-crawler: deja de perder el tiempo con ofertas que no son para ti" width="100%">
  </picture></a>
  <a href="docs/images/banner-dark.svg#gh-dark-mode-only"><picture>
    <source media="(max-width: 600px)" srcset="docs/images/banner-narrow-dark.svg">
    <img src="docs/images/banner-dark.svg" alt="jobs-crawler: deja de perder el tiempo con ofertas que no son para ti" width="100%">
  </picture></a>
</h1>

<p align="center">
  <a href="README.md">English</a> ·
  <a href="README.de.md">Deutsch</a> ·
  <a href="README.ru.md">Русский</a> ·
  <b>Español</b>
</p>

<p align="center">
  <b>Recopila ofertas de portales de empleo, hace que una IA las puntúe según tus criterios y lleva el seguimiento de tus candidaturas.</b><br>
  Funciona en tu propio ordenador. La IA es tu propio agente, o Claude o un modelo de OpenAI o de Google con tu clave de API.
</p>

<p align="center">
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-Apache%202.0-blue" alt="Licencia: Apache 2.0"></a>
  <a href="https://github.com/akolpako/jobs-crawler/actions/workflows/ci-queue.yml"><img src="https://github.com/akolpako/jobs-crawler/actions/workflows/ci-queue.yml/badge.svg?branch=main" alt="CI"></a>
  <a href="CHANGELOG.md"><img src="https://img.shields.io/github/v/tag/akolpako/jobs-crawler?label=version&color=blue" alt="Versión"></a>
</p>

<p align="center">
  <a href="#instalación">Instalación</a> ·
  <a href="#conectar-una-ia">Conectar una IA</a> ·
  <a href="#cómo-funciona">Cómo funciona</a> ·
  <a href="#países-y-portales">Países y portales</a> ·
  <a href="#limitaciones">Limitaciones</a> ·
  <a href="#actualización">Actualización</a> ·
  <a href="#tus-datos">Tus datos</a> ·
  <a href="#documentación">Documentación</a>
</p>

<p>
  <a href="docs/images/pipeline-light.svg#gh-light-mode-only"><picture>
    <source media="(max-width: 600px)" srcset="docs/images/pipeline-narrow-light.svg">
    <img src="docs/images/pipeline-light.svg" alt="Cinco etapas: Collect busca en tus portales, en Evaluate la IA puntúa cada oferta y explica por qué, en Review preseleccionas o descartas, Prepare (opcional) adapta tu CV, Applied registra las respuestas" width="100%">
  </picture></a>
  <a href="docs/images/pipeline-dark.svg#gh-dark-mode-only"><picture>
    <source media="(max-width: 600px)" srcset="docs/images/pipeline-narrow-dark.svg">
    <img src="docs/images/pipeline-dark.svg" alt="Cinco etapas: Collect busca en tus portales, en Evaluate la IA puntúa cada oferta y explica por qué, en Review preseleccionas o descartas, Prepare (opcional) adapta tu CV, Applied registra las respuestas" width="100%">
  </picture></a>
</p>

<a href="docs/images/tour-light.gif#gh-light-mode-only"><picture><img src="docs/images/tour-light.gif" alt="Un día con jobs-crawler: el Digest, una oferta filtrada con la cita que lo motivó, la revisión de la franja verde con el teclado, una candidatura marcada como enviada" width="100%"></picture></a>
<a href="docs/images/tour-dark.gif#gh-dark-mode-only"><picture><img src="docs/images/tour-dark.gif" alt="Un día con jobs-crawler: el Digest, una oferta filtrada con la cita que lo motivó, la revisión de la franja verde con el teclado, una candidatura marcada como enviada" width="100%"></picture></a>

<p align="center"><sub>Datos inventados: ninguna empresa ni oferta de estas imágenes existe.</sub></p>

## Instalación

Necesitas [Docker](https://docs.docker.com/get-docker/) con Compose, y Git. En Windows, ejecuta los comandos en [WSL](https://learn.microsoft.com/windows/wsl/install).

```sh
git clone https://github.com/akolpako/jobs-crawler.git
cd jobs-crawler
git checkout "$(git tag --sort=-v:refname | head -n 1)"
docker volume ls -q | grep -x jobs-crawler_mongo-data || docker compose up -d --build
```

Esto descarga la versión más reciente y la inicia, salvo que en este ordenador ya haya una copia. La primera compilación tarda varios minutos. Después abre <http://localhost:8731>.

Si solo aparece `jobs-crawler_mongo-data`, no se ha iniciado nada: una segunda copia se apropiaría de la base de datos de la primera. [Qué hacer en ese caso](docs/configuration.md#a-copy-that-is-already-there).

> [!WARNING]
> No hay inicio de sesión. Cualquiera que llegue al puerto puede leer y modificar todos tus datos, incluido tu CV, y gastar dinero con tu clave de IA. La aplicación solo escucha en `localhost`: no abras su puerto a una red. Más información en [SECURITY](SECURITY.md).

### Configúralo

La aplicación empieza con una breve configuración inicial. En la mayoría de las páginas puedes dejar los valores predeterminados, y todo se puede cambiar más tarde en Settings.

> [!IMPORTANT]
> Todos los portales están desactivados hasta que los actives. Algunos prohíben el acceso automatizado en sus condiciones de uso: léelas antes.

1. **Qué buscas:** tus países, de una a cinco palabras de búsqueda y las palabras que el título de una oferta debe o no debe contener.
2. **Qué te importa:** reglas excluyentes (*Hard rules*) que eliminan una oferta, y puntos a favor y en contra (*Pluses* y *Minuses*) con pesos que puntúan las demás.
3. **Dónde buscar:** activa los portales que quieras.
4. **Quién evalúa:** tu agente o tu clave de API; consulta [Conectar una IA](#conectar-una-ia).

<details>
<summary><b>Ver la configuración inicial</b> (30 segundos)</summary>
<br>
<a href="docs/images/onboarding-light.gif#gh-light-mode-only"><picture><img src="docs/images/onboarding-light.gif" alt="Las diez páginas de la configuración inicial: idioma, país, palabras de búsqueda, filtro de títulos, reglas excluyentes, puntos a favor y en contra, fuentes, evaluación, CV y un resumen" width="100%"></picture></a>
<a href="docs/images/onboarding-dark.gif#gh-dark-mode-only"><picture><img src="docs/images/onboarding-dark.gif" alt="Las diez páginas de la configuración inicial: idioma, país, palabras de búsqueda, filtro de títulos, reglas excluyentes, puntos a favor y en contra, fuentes, evaluación, CV y un resumen" width="100%"></picture></a>
</details>

Después pulsa el botón de inicio de **Collect**. Para que las ofertas reciban una puntuación, conecta una IA.

### O deja que lo haga un agente de IA

Dale a Claude Code, o a otro agente de programación con terminal, el prompt de [Instalar con un agente](docs/install-with-an-agent.md). Instala la aplicación, te pregunta qué buscas y guarda la configuración cuando le das el visto bueno. Activar los portales queda en tus manos.

## Conectar una IA

Recopilar no requiere IA; puntuar, sí. Usa tu agente, tu clave de API o ambos.

| | Tu agente | Tu clave de API |
|---|---|---|
| **Necesitas** | [Claude Code](https://claude.com/claude-code) u otro agente compatible con MCP | una clave de API de Anthropic, de OpenAI o de Google |
| **Pagas** | con el plan de tu agente | por token; con un límite de gasto por ejecución si lo fijas |
| **Lo inicias** | en el chat: `/jobs run` en Claude Code | con el botón de inicio de Evaluate |

### La skill /jobs

La skill está escrita para Claude Code. Instálala desde la raíz de este repositorio:

```sh
mkdir -p ~/.claude/skills ~/.claude/agents
ln -sfn "$PWD/claude/skills/jobs" ~/.claude/skills/jobs
ln -sf "$PWD"/claude/agents/jobs-*.md ~/.claude/agents/
```

En la carpeta donde inicias Claude Code, añade un `.mcp.json`:

```json
{"mcpServers": {"jobs": {"type": "http", "url": "http://localhost:8731/mcp"}}}
```

Ahora `/jobs run` recopila, evalúa e informa. [Todos los comandos y la configuración en Windows](docs/skill.md). Cualquier otro agente se conecta a la misma dirección y obtiene las mismas [herramientas MCP](docs/mcp.md), sin la skill.

### Tu clave de API

Introduce la clave en Settings → AI y, si quieres, un límite de gasto por ejecución, y guarda los modelos propuestos; la primera es la más cara, porque se prepara una ficha de cada empresa. La evaluación solo empieza cuando pulsas el botón. [Qué se envía al proveedor](docs/ai.md).

| Proveedor | Necesitas | Probado |
|---|---|---|
| Anthropic | una clave de API de Anthropic | con el servicio real |
| OpenAI | una clave de API de OpenAI | todavía no con la API real, solo con respuestas inventadas escritas según su documentación; [abre una incidencia](https://github.com/akolpako/jobs-crawler/issues/new/choose) si algo falla |
| Google Gemini | una clave de API de Gemini | el filtro y la puntuación de ofertas con la API real; el resto solo con respuestas inventadas escritas según su documentación; [abre una incidencia](https://github.com/akolpako/jobs-crawler/issues/new/choose) si algo falla |

Sin clave de API, la [skill /jobs](#la-skill-jobs) de Claude Code se encarga de las tareas de IA.

> [!NOTE]
> Con la clave y los modelos guardados, los consejos sobre tu CV se inician solos después de subirlo: esto envía su texto al proveedor del modelo (Anthropic, OpenAI o Google) y cuesta dinero. Para evitarlo, pon *CV review* en *Off* en Settings → AI y guarda antes de subirlo.

## Cómo funciona

1. **Collect.** El servidor busca en tus portales, de forma programada o al pulsar el botón. Elimina los títulos que no encajan y fusiona los duplicados.
2. **Evaluate.** La IA aplica tus reglas excluyentes y marca los puntos a favor y en contra. El servidor los convierte en una puntuación de 0 a 100 y en una franja verde, amarilla o roja.
3. **Review.** Ves cada oferta con los motivos de su puntuación y una ficha de la empresa, y la preseleccionas (*Shortlist*) o la descartas (*Reject*).
4. **Prepare** (opcional). La aplicación muestra cómo lee tu CV un sistema de seguimiento de candidatos (ATS) y qué palabras de la oferta le faltan. La IA puede añadir consejos. La candidatura la envías tú.
5. **Applied.** Anotas las respuestas en una cronología. Tras 14 días sin novedades, la aplicación te recuerda que vuelvas a escribir a la empresa.

Con la programación activada, si el servidor se ha saltado más de un día, [recopila en cuanto arranca](docs/api.md).

<table>
  <tr>
    <td width="50%"><a href="docs/images/rules-light.png#gh-light-mode-only"><img src="docs/images/rules-light.png" alt="Settings, Criteria: las reglas excluyentes (Hard rules), cada una con lo que descarta una oferta y lo que la deja en duda"></a><a href="docs/images/rules-dark.png#gh-dark-mode-only"><img src="docs/images/rules-dark.png" alt="Settings, Criteria: las reglas excluyentes (Hard rules), cada una con lo que descarta una oferta y lo que la deja en duda"></a><br><b>Tus reglas.</b> Lo que excluye una oferta, con tus palabras.</td>
    <td width="50%"><a href="docs/images/filtered-light.png#gh-light-mode-only"><img src="docs/images/filtered-light.png" alt="Evaluate, Filtered: una oferta filtrada por el nivel y por el idioma, con las dos citas"></a><a href="docs/images/filtered-dark.png#gh-dark-mode-only"><img src="docs/images/filtered-dark.png" alt="Evaluate, Filtered: una oferta filtrada por el nivel y por el idioma, con las dos citas"></a><br><b>Filtrada, con la cita.</b> Las palabras de la oferta que incumplen una regla.</td>
  </tr>
  <tr>
    <td width="50%"><a href="docs/images/rated-light.png#gh-light-mode-only"><img src="docs/images/rated-light.png" alt="Review: una oferta con una puntuación de 95, sus puntos a favor, el salario, el lugar y los botones Shortlist y Reject"></a><a href="docs/images/rated-dark.png#gh-dark-mode-only"><img src="docs/images/rated-dark.png" alt="Review: una oferta con una puntuación de 95, sus puntos a favor, el salario, el lugar y los botones Shortlist y Reject"></a><br><b>Una puntuación con motivos.</b> Preselecciona o descarta con una sola tecla.</td>
    <td width="50%"><a href="docs/images/prepare-light.png#gh-light-mode-only"><img src="docs/images/prepare-light.png" alt="Prepare: qué términos técnicos de una oferta aparecen en el CV y cuáles faltan"></a><a href="docs/images/prepare-dark.png#gh-dark-mode-only"><img src="docs/images/prepare-dark.png" alt="Prepare: qué términos técnicos de una oferta aparecen en el CV y cuáles faltan"></a><br><b>Tu CV frente a la oferta.</b> Las palabras que tiene y las que le faltan.</td>
  </tr>
</table>

La interfaz está en inglés, alemán y ruso, tiene un tema claro y otro oscuro, y se adapta al móvil.

## Países y portales

| País | Portales |
|---|---|
| <img src="docs/images/country-ch.svg" width="20" height="15" alt=""> Suiza | jobs.ch, SwissDevJobs, LinkedIn |
| <img src="docs/images/country-es.svg" width="20" height="15" alt=""> España | Tecnoempleo, LinkedIn |
| <img src="docs/images/country-ru.svg" width="20" height="15" alt=""> Rusia | hh.ru, LinkedIn |

Las [condiciones de hh.ru](https://hh.ru/terms) prohíben la recopilación automatizada: activarlo o no es decisión tuya. LinkedIn está bloqueado en Rusia y casi no tiene vacantes para el país.

Habrá más países. [Cómo añadir un país o un portal](docs/countries.md).

## Limitaciones

- Está hecho para una sola persona: no hay inicio de sesión y solo escucha en `localhost`.
- Nunca envía candidaturas ni escribe a nadie por ti.

## Actualización

En la carpeta `jobs-crawler`, con la aplicación en marcha. La primera línea hace una copia de seguridad de la base de datos:

```sh
scripts/backup.sh ~/backups/jobs
git fetch --tags
git checkout "$(git tag --sort=-v:refname | head -n 1)"
docker compose up -d --build
```

El servidor actualiza por sí solo la base de datos al arrancar. No hay vuelta atrás, salvo con [la copia de seguridad](docs/configuration.md#backup-and-restore). Si copiaste la skill /jobs en lugar de enlazarla, vuelve a copiarla ([cómo hacerlo](docs/skill.md)). Qué ha cambiado y si tienes que hacer algo: [CHANGELOG](CHANGELOG.md).

## Tus datos

Todo se guarda en la base de datos MongoDB de tu ordenador. Esto es lo que sale de él:

- **A la IA** (tu agente, o Anthropic, OpenAI o Google con tu clave): las ofertas y tus criterios. El texto de tu CV solo se le envía para obtener consejos sobre él, que con [tu clave de API](#tu-clave-de-api) se inician al subirlo.
- **A la búsqueda web de la IA:** los nombres de las empresas, para elaborar sus fichas.
- **A los portales de empleo que hayas activado:** tus palabras de búsqueda y ubicaciones.
- **A los sitios web de las empresas que contratan:** solicitudes de la página de una oferta cuando el portal de empleo no da su texto completo.
- **Descargas:** los logotipos de las empresas, desde los portales de empleo y los sitios web de las propias empresas, y las localidades de tus países, desde geonames.org.

## Documentación

| Usarlo | Modificarlo |
|---|---|
| [Configuración](docs/configuration.md): puertos, copia de seguridad, exportación e importación | [Contribuir](CONTRIBUTING.md) |
| [La skill /jobs](docs/skill.md) y [MCP](docs/mcp.md) | [Desarrollo](docs/development.md) y [arquitectura](docs/architecture.md) |
| [La evaluación con una clave de API y el CV](docs/ai.md) | [API REST](docs/api.md) |

¿Has encontrado un error o un portal ha dejado de funcionar? [Abre una incidencia](https://github.com/akolpako/jobs-crawler/issues/new/choose), sin textos de ofertas ni datos personales.

## Descargo de responsabilidad

jobs-crawler es un proyecto independiente de código abierto, creado para la búsqueda de empleo de una sola persona.

- **Sin afiliación.** No está afiliado a LinkedIn, JobCloud (jobs.ch), SwissDevJobs, Cyberempleo S.L. (Tecnoempleo) ni HeadHunter (hh.ru), ni cuenta con su autorización o respaldo; sus nombres son marcas de sus respectivos titulares.
- **Tu responsabilidad.** Todas las fuentes están desactivadas hasta que las actives. Cumplir las condiciones de uso de los portales y la legislación de tu país es responsabilidad exclusivamente tuya.
- **Para tu propio uso.** Lo que recopila la herramienta se queda en tu ordenador y no está pensado para volver a publicarse ni revenderse.
- **Sin garantía.** Consulta [LICENSE](LICENSE).

Si gestionas uno de estos portales y quieres que se retire, abre una incidencia.

## Licencia

Apache-2.0; consulta [LICENSE](LICENSE) y [NOTICE](NOTICE). Los datos de localidades y las fuentes tipográficas conservan sus propias licencias, indicadas en `NOTICE`.
