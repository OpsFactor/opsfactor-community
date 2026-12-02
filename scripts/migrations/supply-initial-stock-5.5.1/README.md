# Upgrade do schema compartilhado do Community

Pacote exclusivo de uma instalação Community independente. A tabela de perfil é compartilhada pelo código Community e Enterprise, mas o Community oferece somente estoque inicial agregado. Este ajuste não tem relação com a numeração de releases do Legado.

Em janela de manutenção, com backup recuperável, instância sem escritas e origem verificada, aplique apenas o `001-shared-schema` da engine alvo, depois `002-profile-backfill.sql` e `003-verify-cutover.sql`. Todas as contagens devem retornar zero antes de abrir a aplicação nova. Se alguma coluna já existir, inspecione o schema e reconcilie apenas o DDL pendente. A migração suporta instalações com ajuste de schema automático desligado. Os campos de resultados compartilhados permanecem nulos e nenhuma tabela privada de lotes é criada.

O backfill é exclusivamente Community. Nunca rode o `002` em banco usado pelo Enterprise, pois o script fixa todos os perfis como agregados. A versão anterior ignora as colunas aditivas. Preserve a coluna anterior e o snapshot do perfil para rollback.

Antes de abrir a aplicação, execute `005-shipment-snapshot-column-<engine>.sql` e `006-verify-shipment-snapshot.sql`. O primeiro cria somente o indicador nullable usado pela entidade de Supply Plan compartilhada. A contagem deve ser zero no corte inicial. O Community não cria nem preenche a tabela privada de movimentos de remessa.

Execute também `007-order-line-snapshot-column-<engine>.sql` e `008-verify-order-line-snapshot.sql`. A contagem deve ser zero. O indicador pertence à entidade de Supply Plan compartilhada, enquanto a fotografia de detalhe por ordem permanece privada.


Após 007/008, antes de liberar novas escritas, execute 009-historical-balance-backfill.sql e confira 010-verify-historical-balance.sql. O total antigo vira saldo sem remessa e a parcela de remessa zero por convenção; os marcadores de fotografia continuam nulos. Linhas parcialmente preenchidas ficam intactas e devem ser reconciliadas.
