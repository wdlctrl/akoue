<p align="center"><img src="fastlane/metadata/android/en-US/images/icon.png" width="140"></p>
<h1 align="center">akoue</h1>
<h4 align="center">Player de música offline, minimalista e tipográfico, para Android.</h4>
<p align="center"><code>&gt; local audio. zero noise.</code></p>
<p align="center">
    <a href="https://www.gnu.org/licenses/gpl-3.0"><img src="https://img.shields.io/badge/license-GPL%20v3-FF5500.svg?style=flat"></a>
    <img src="https://img.shields.io/badge/Android-7.0%2B-18181B.svg?style=flat">
</p>

## Capturas de tela

<p align="center">
    <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.jpg" width="200">
    <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.jpg" width="200">
    <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/5.jpg" width="200">
    <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/9.jpg" width="200">
    <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/7.jpg" width="200">
    <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/8.jpg" width="200">
</p>

## Sobre

**akoue** vem do grego ἄκουε, "ouça!". É um player para a sua biblioteca local, com tela preta, tipografia grande e nada entre você e a música. Não tem anúncios, rastreadores nem Google Play Services, e não precisa de internet.

A interface está em inglês e em português do Brasil e segue o idioma do aparelho.

## Recursos

- Tela inicial panorâmica: faixas, álbuns, artistas, gêneros, playlists e pastas, deslizando para os lados. Você escolhe quais abas aparecem e em que ordem.
- Filtro instantâneo na parte de baixo da tela, ao alcance do polegar. Procura em título, artista, álbum, formato e pasta.
- Operadores no filtro: `ext:flac`, `kbps:>300`, `year:2010..2020`, `dur:<3m`, `path:rock`, `plays:0`, `added:<30d`, `last:>180d`, `is:lossless`, com `-` para excluir. Toque em `?` no filtro para ver todos.
- Deslize uma faixa para a direita para pôr numa playlist, ou segure para abrir o menu e selecionar várias.
- Importa e exporta playlists `.m3u`.
- Edição de tags, faixas ocultas e as mais tocadas.
- Capa própria para playlists e para álbuns. A do álbum é gravada dentro dos arquivos, e outros players também a veem.
- Reprodução com Media3 ExoPlayer, com ReplayGain, capas embutidas e suporte a vários artistas, discos e tipos de lançamento.
- Cinco cores de destaque e capas quadradas ou redondas.

## Permissões

- Armazenamento (`READ_MEDIA_AUDIO`, `READ_EXTERNAL_STORAGE`) para ler e tocar as suas músicas.
- Serviços (`FOREGROUND_SERVICE`, `WAKE_LOCK`) para a música continuar tocando em segundo plano.
- Notificações (`POST_NOTIFICATIONS`) para mostrar a reprodução e o carregamento da biblioteca.

## Compilando

Você precisa de:

- JDK 21
- Android SDK, com o NDK `28.2.13676358` e o CMake (o `musikr` compila a TagLib em C++)

```bash
git clone --recurse-submodules https://github.com/wdlctrl/akoue.git
cd akoue
./gradlew :app:assembleDebug
```

O submódulo `media` aponta para [wdlctrl/media](https://github.com/wdlctrl/media), um fork do Media3 mantido pelo Auxio com uma correção de compilação na branch `akoue`.

O APK sai em `app/build/outputs/apk/debug/app-debug.apk`. O identificador do app é `dev.wdlctrl.akoue` (`dev.wdlctrl.akoue.debug` na versão de testes).

## Créditos

O akoue é um fork do [**Auxio**](https://github.com/OxygenCobalt/Auxio), de Alexander Capehart (OxygenCobalt) e colaboradores. Todo o motor do app vem de lá: a leitura da biblioteca (`musikr`), a reprodução, a fila, os widgets e o serviço de mídia. Obrigado pelo trabalho excelente e por publicá-lo como software livre.

**Aviso de modificação:** este projeto foi modificado a partir do Auxio 4.1.5 desde novembro de 2026. A interface original (Fragments/XML) foi substituída por uma nova, em Jetpack Compose. Foram adicionadas edição de tags, estatísticas de reprodução e faixas ocultas, e o app ganhou nova marca e novo identificador. O histórico completo das mudanças está no git.

Os avisos de copyright originais foram mantidos nos arquivos que vêm do Auxio.

Fontes incluídas:

- [Inter](https://github.com/rsms/inter), © The Inter Project Authors, sob a SIL Open Font License 1.1 ([`licenses/Inter-OFL.txt`](licenses/Inter-OFL.txt)).
- [JetBrains Mono](https://github.com/JetBrains/JetBrainsMono), © The JetBrains Mono Project Authors, sob a SIL Open Font License 1.1 ([`licenses/JetBrainsMono-OFL.txt`](licenses/JetBrainsMono-OFL.txt)).

## Licença

[![GNU GPLv3](https://www.gnu.org/graphics/gplv3-127x51.png)](https://www.gnu.org/licenses/gpl-3.0.html)

O akoue é software livre: você pode redistribuí-lo e/ou modificá-lo sob os termos da [GNU General Public License](https://www.gnu.org/licenses/gpl.html), publicada pela Free Software Foundation, na versão 3 da licença ou, a seu critério, em qualquer versão posterior. Veja [`LICENSE`](LICENSE).
