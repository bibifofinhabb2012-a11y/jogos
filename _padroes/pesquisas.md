# Pesquisas na web já feitas

Antes de pesquisar, rode: bash _padroes/ferramentas/pesquisa.sh buscar <termo>. Nota de versão com mais de 60 dias deve ser refeita.

## androidx.media3 versão estável
- Data: 2026-12-20
- Tipo: versao
- Resposta: 1.11.1 (10/09/2026); anterior 1.11.0 (05/08/2026). Dado do buscador, não conferido por mim.
- Fonte: https://developer.android.com/jetpack/androidx/releases/media3

## Eloquence x eSpeak NG: por que respondem rápido (NVDA)
- Data: 2026-12-23
- Tipo: fato
- Resposta: Ambos usam síntese por formantes (gera o som por regras, sem carregar gravações): latência baixa e pronúncia constante em velocidade alta. Não há medição publicada de Eloquence x eSpeak x RHVoice/Phonon; é relato de usuário.
- Fonte: https://news.ycombinator.com/item?id=28652095 https://github.com/nvaccess/nvda/wiki/ExtraVoices

## Gradium Phonon (TTS local) e como criar voz por formantes
- Data: 2026-12-23
- Tipo: versao
- Resposta: Phonon é TTS neural que roda em CPU (6x tempo real num núcleo de MacBook, segundo a própria Gradium), por isso responde mais devagar que formantes. Voz por formantes: variante do eSpeak NG (arquivo de texto) ou motor Klatt como o NV Speech Player.
- Fonte: https://gradium.ai/blog/gradium-releases-phonon https://github.com/nvaccess/NVSpeechPlayer

## Zelda Ocarina of Time acessível no Android
- Data: 2026-12-24
- Tipo: fato
- Resposta: Ship of Harkinian tem leitor embutido (diálogos, menus, área, botão de ação; só eng/fra/ger), sem pistas sonoras de navegação. Ports Android caem no SpeechLogger (mudos): falta um sintetizador Android via JNI. Exige ROM própria.
- Fonte: https://github.com/HarbourMasters/Shipwright e https://github.com/Waterdish/Shipwright-Android

## Receptor RTL-SDR e cabo AIOC (preços)
- Data: 2026-12-25
- Tipo: fato
- Resposta: RTL-SDR Blog V4 no Mercado Livre entre R$356 (só o dongle) e R$790 (kit com antena); só recebe. AIOC da NA6D montado US$33, dá áudio e PTT ao UV-5R pelo PC.
- Fonte: mercadolivre.com.br; na6d.com/products/aioc-ham-radio-all-in-one-cable
