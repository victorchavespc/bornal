# Cadastro no Google (Android Developer Console)

Consultado em 24/12/2026 nas páginas oficiais do Google (links no fim).

## É preciso agora?
Conferido em 25/12/2026. A página de perguntas diz que a regra ainda não vale para APK instalado direto pela pessoa.
A página da distribuição limitada é mais dura: no Brasil, desde 30/09/2026, pacote não registrado não se instala.
As duas não combinam. Se o celular bloquear, há saída nele mesmo, sem computador: opções do desenvolvedor, permitir
apps de desenvolvedores não verificados, reiniciar, esperar 1 dia e escolher por tempo indeterminado. Com essa
permissão desligada, a atualização de app não registrado também falha.

**Para usar a conta gratuita, o mais seguro é registrar o pacote antes de instalar o primeiro APK.**
A conta gratuita só aceita pacote "nunca visto no Android". O Google não diz se instalar direto já
conta. Se contar, a saída seria a conta completa (US$ 25) ou trocar o pacote, o que quebraria a atualização.

## Dados do Bornal
- Pacote: `io.github.victorchavespc.bornal`
- Certificado SHA-256: `AA:13:8A:5C:26:73:E8:FD:92:64:1F:E8:06:F3:7E:46:D4:53:35:BF:3A:9D:89:5F:12:92:21:77:31:AF:94:86`

## Passos
1. Na conta Google, ter a verificação em duas etapas ligada.
2. Abrir https://android.google.com/developerconsole/developers e entrar.
3. Escolher Limited distribution (gratuita) e Personal. Vincular o perfil de pagamentos (nome e endereço) e informar um e-mail de contato. Não pede documento.
4. Package names > Register package name: colar o pacote e dar um nome.
5. Add key: colar o certificado SHA-256 acima. Confirmar e esperar o e-mail de registro.
6. Devices: dar um nome ao celular, abrir o link (ou QR Code) nele, gerar o código, digitar o código no console e tocar em Add device. O link vale 7 dias.

## Limites
- Até 50 celulares, autorizados um a um. Em celular não autorizado o Android pode recusar a instalação e a atualização.
- As páginas em developer.android.com não dizem o que acontece num celular não autorizado sem internet: falta testar em aparelho.
- Saída oficial para celular não autorizado: liberar apps não registrados nas opções do desenvolvedor (espera única de 1 dia).
- Conta gratuita pode virar completa depois; o contrário não.

## Fontes
- https://support.google.com/android-developer-console/answer/17131204
- https://support.google.com/android-developer-console/answer/16640821
- https://developer.android.com/developer-verification/guides/limited-distribution
- https://developer.android.com/developer-verification/guides/faq
