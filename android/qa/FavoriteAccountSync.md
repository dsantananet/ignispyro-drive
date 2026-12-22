# Favoritos por conta: integração Android isolada

A versão pública 0.3.17 mantém os favoritos no dispositivo. Este protótipo não é
chamado pela Activity, não cria contas e não liga rede em produção.

## Pré-requisitos para ligar o cliente

- Confirmar emissor HTTPS de produção, cliente público Android e URI de retorno
  HTTPS verificado no App Link com o pacote e certificado oficiais. Abrir o
  navegador do sistema, usar código de autorização com PKCE S256 (RFC 8252),
  validar state/nonce e nunca recolher palavra-passe ou reutilizar cookies/sessão
  do browser na app. A conta web e a app devem resolver para a mesma identidade
  estável validada pelo servidor (issuer + subject), não nomes ou emails.
- O Worker precisa validar assinatura, emissor, expiração, audiência dedicada
  e scope drive:favorites. Apenas o servidor decide a conta; os pedidos não
  contêm accountId. A aplicação não pede scopes de perfis, reportes ou GPS.
- Access token em memória. Se for necessário refresh persistente, usar Android
  Keystore com chave não exportável para cifrar o único refresh token; limpar no
  logout, alteração de conta e revogação. Não copiar para backup, logs ou links.
  Fechar a sessão na app sem apagar dados locais por omissão; se o IdP oferecer
  revogação, executá-la e explicar quando estiver offline.
- Não conservar uma lista cloud de sessão numa área anónima. Antes de importar
  favoritos locais existentes ou copiar da nuvem para o dispositivo, mostrar a
  conta de destino e confirmar as cinco vagas. Mantenha snapshots/planos de sessão
  separados por identidade. Cada logout/troca de conta incrementa epoch, cancela
  trabalho pendente e invalida respostas/planos da sessão anterior.
- Opt-in e envio explícitos; GET/PUT com sessão corrente. Comparar baseline por
  conta, versão numérica de nuvem e edição local. Rever divergências e confirmar
  o resultado antes de PUT. Em 409, recomputar o merge e pedir revisão, nunca
  reenviar automaticamente. Manter ambos só numa vaga extra livre. Qualquer
  deleção precisa ser explícita. Apagar da nuvem e apagar no aparelho são ações
  distintas e confirmadas, deixando revisão tombstone no servidor.
- Modo anónimo continua local e offline. A integração não recebe histórico de
  GPS, rotas, ETA, avaliações, alertas, identidade ou dados do aparelho.
- Bloqueio de release: descobrir produção, testar PKCE + App Link oficial em dois
  utilizadores de teste, autenticação expirada/revogada, 401/403/429, respostas
  cruzadas no logout, revisão concorrente, conflito, exclusão cloud, modo offline
  e retomada. Confirmar também testes web e isolamento entre contas antes de
  assinar uma versão nova. Não testar com a conta pessoal nem favoritos reais.

Referências: https://www.rfc-editor.org/rfc/rfc8252 e
https://developer.android.com/privacy-and-security/keystore .