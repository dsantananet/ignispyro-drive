# Favoritos partilhados — candidato V1 não publicado

Este candidato conserva o Worker e domínio de produção, as flags e bindings de tráfego/rotas, comunidade, avaliação e pesquisa existentes. Só introduz bindings SQL separados e uma quota de autenticação separada. A autenticação continua desligada; a administração Google de avaliações permanece desligada. O QA tem Worker, domínio, segredos e dados próprios. Não copiar credenciais, namespaces, sessões ou favoritos entre ambientes.

Antes da ativação:
1. Confirmar no QA com contas autorizadas distintas, usando apenas locais fictícios: conta A grava conscientemente um favorito, Android e Web A veem o mesmo, conta B não o vê, e logout/remoção só afetam o âmbito indicado. Não usar favoritos reais nem registar identificadores de conta.
2. Confirmar configurações oficiais do projeto Google Drive (origem HTTPS de produção, credencial Android assinada e aprovação/publicação do consentimento antes de abrir ao público). Sem esse passo manter o modo de testes e a allowlist, sem dados reais.
3. No Worker de produção exclusivamente, configurar segredos de runtime HMAC de conta e taxa inéditos, independentes e encriptados; se modo restrito também a lista de testers. Não copiar os valores do QA. Uma rotação indiscriminada do HMAC de conta perde a associação com os favoritos existentes; não rodar depois de ativado sem plano de migração.
4. Subir candidato com a feature desligada e confirmar rotas/TomTom, comunidade, pesquisa OSM e feedback estáveis; só depois realizar ativação coordenada. Verificar GET público config, resposta anónima 401 nos favoritos quando ativo e administração Google de feedback 404. Usar testes reais autorizados antes de comunicar disponibilidade.
5. O manifesto Android só sai depois da confirmação pública do APK assinado e checksum integral. Atualizar o manifesto e ligação do rodapé no mesmo commit quando adequado. Não apontar para builds QA nem incluir binários ou chaves.
6. Rollback funcional: desligar `GOOGLE_FAVORITES_ENABLED` e manter os bindings/SQLite intactos. Não reverter o histórico de migração nem apagar dados/sessões do QA automaticamente. O caminho antigo de favoritos locais permanece disponível.

### Validação do mapa e cópia local

Em QA, confirmar que os favoritos da conta aparecem sem importação local; a cópia é voluntária e não escreve na nuvem. Slots ocupados exigem confirmação adicional. Ao terminar sessão, os marcadores da conta desaparecem; só as cópias explícitas permanecem.

O logótipo abre o portal IGNISPYRO noutro separador, sem transmitir a referência nem partilhar a sessão Drive. O manifesto beta.3 refere o artefacto beta.3 assinado, nunca a build QA.

Na beta.4, os pontos de interesse e as fotografias ficam no armazenamento local do navegador, não são enviados aos favoritos Google. O manifesto aponta apenas para o APK beta.4 assinado do GitHub.

Na beta.5, os avatares ilustrados usam apenas uma opção visual guardada neste navegador, sem solicitar perfil Google ou fazer sincronização.

### Preferência visual na conta (avatar)

No candidato beta.6, `GOOGLE_PROFILE_AVATAR_ENABLED` só é ligado após a validação do candidato Android e mantém a mesma lista de contas autorizadas. Não é necessário nenhum novo secret, migração ou conta Google. O endpoint privado guarda apenas um dos seis códigos de desenho, sem nome, email, imagem, foto de perfil ou tokens. Ativar a flag não amplia as duas contas autorizadas. A aplicação consulta a preferência ao entrar, mas só grava por escolha explícita; a opção «Remover avatar da conta» apaga apenas essa preferência. A cópia visual local e os favoritos são independentes.
