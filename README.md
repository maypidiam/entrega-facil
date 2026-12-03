# Entrega Fácil — projeto Android inicial

Aplicativo Android nativo em Kotlin + Jetpack Compose.

## O que já está implementado
- Painel com contadores de pendentes e entregues.
- Listas separadas; ao marcar como entregue, o pedido passa para Entregues.
- Cliente e bairro em destaque nas duas listas.
- Cadastro e edição manual, exclusão e busca.
- Campo para colar uma mensagem do WhatsApp e tentar preencher automaticamente os campos.
- Serviço Android `NotificationListenerService` que observa notificações dos pacotes WhatsApp Messenger (`com.whatsapp`) e WhatsApp Business (`com.whatsapp.w4b`), tentando extrair dados e salvar pedidos localmente.
- Dados armazenados localmente no aparelho via SharedPreferences/JSON.

## Como abrir e gerar APK
1. Instale o Android Studio (versão atual) em um computador.
2. Abra a pasta `EntregaFacilAndroid` no Android Studio.
3. Aguarde a sincronização do Gradle e instale os componentes Android SDK solicitados.
4. Conecte o Android com depuração USB ou use um emulador.
5. Use **Build > Build Bundle(s) / APK(s) > Build APK(s)**.
6. Para ativar a captura: no app, toque no ícone de sino e habilite **Entrega Fácil / Captura de pedidos do WhatsApp** em Acesso às notificações do Android.

## Limitações importantes da captura
- O Android entrega ao serviço somente o conteúdo disponibilizado nas notificações. Não é acesso ao histórico nem leitura direta do grupo.
- O WhatsApp pode agrupar notificações, ocultar prévias, não notificar mensagens com o app aberto, ou omitir parte do texto. Nesses casos a captura pode não gerar pedido.
- O serviço pode receber notificações de conversas individuais e grupos; a API de notificações nem sempre permite identificar com segurança o grupo de origem.
- O parser inicial é baseado em padrões simples, não em IA. Mensagens fragmentadas não são consolidadas automaticamente nesta versão. Confira e edite os pedidos antes de sair para entregar.
- O app não envia mensagens, não acessa contatos e não faz integração oficial com a WhatsApp Cloud API.
- Os pedidos ficam no aparelho. Desinstalar ou limpar os dados do app pode apagá-los; faça cópias de segurança antes de uso operacional.

## Próximas melhorias recomendadas
1. Testes com diferentes notificações reais e ajustes do parser para os formatos do grupo.
2. Consolidação segura de mensagens fragmentadas com tela de revisão.
3. Banco Room e exportação/backup.
4. Proteção de dados e política de privacidade antes de distribuição.
5. Teste em seu modelo específico de Android e assinatura de release.

## Gerar o APK sem instalar Android Studio no computador

O projeto inclui um fluxo de compilação na nuvem pelo GitHub Actions:

1. Crie uma conta gratuita em https://github.com/ (se ainda não tiver).
2. No GitHub, crie um repositório novo chamado `EntregaFacilAndroid`.
3. Envie todos os arquivos desta pasta para o repositório, mantendo também a pasta oculta `.github/workflows`.
4. Abra a aba **Actions**, selecione **Gerar APK Android** e toque em **Run workflow**.
5. Quando a execução terminar com sucesso, abra a execução e baixe o artefato **EntregaFacil-debug-apk**.
6. No Android, abra o APK baixado e autorize a instalação desta fonte quando o sistema solicitar.

O APK `debug` serve para testes. Ainda não é uma versão publicada/assinada para distribuição.

## Importar pedido compartilhando do WhatsApp

Também foi adicionado suporte a receber texto compartilhado por outros aplicativos. No WhatsApp, pressione e copie a mensagem ou use **Compartilhar** quando essa opção estiver disponível e escolha **Entrega Fácil**. O app abre o formulário com o texto para revisão; confira os campos e toque em **Salvar**. O compartilhamento não dá acesso ao histórico do grupo e mensagens divididas ainda precisam ser conferidas/completadas manualmente.
