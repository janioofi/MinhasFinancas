# Minhas Finanças

Aplicativo Android de controle financeiro pessoal desenvolvido em **Kotlin** com **Jetpack Compose**. Ele permite registrar despesas, organizar categorias, acompanhar formas de pagamento e analisar os gastos por meio de relatórios e gráficos configuráveis.

## Versão 2.1

- Corrige os gráficos de pizza e rosca e mantém os gráficos somente em **Relatórios**.
- Organiza orçamentos e despesas recorrentes na aba **Planejamento**.
- Ordena os gastos recentes pela data de criação, sem alterar a posição ao editar.
- Atualiza o ícone do aplicativo e ajusta os rótulos da navegação.

## Principais recursos

- Cadastro, edição e exclusão de despesas.
- Registro por voz com interpretação automática de valor, categoria e data.
- Categorias personalizadas com nome, cor e ícone.
- Formas de pagamento:
  - Pix
  - Débito
  - Crédito
  - Crédito parcelado
  - Dinheiro
  - Boleto
- Controle de parcelas para compras no crédito.
- Cadastro e acompanhamento de cartões de crédito.
- Registro de faturas pagas.
- Histórico completo de despesas.
- Orçamentos mensais gerais e por categoria, com acompanhamento de limites.
- Despesas recorrentes diárias, semanais, mensais ou anuais, com confirmação antes de lançar.
- Sincronização manual com PostgreSQL.
- Funcionamento local com armazenamento Room.
- Exportação de relatórios em CSV e PDF.

## Tela inicial

A tela inicial apresenta:

- Total de gastos do mês.
- Variação em relação ao mês anterior.
- Últimos gastos adicionados, do mais recente para o mais antigo.

Os gráficos de gastos aparecem somente na aba **Relatórios**. Orçamentos mensais e despesas recorrentes ficam juntos na aba **Planejamento**, separados da tela inicial.

Os orçamentos podem ser definidos para o total de gastos ou individualmente por categoria. É possível navegar entre meses para consultar e manter o histórico. Os limites são armazenados localmente no aparelho.

As recorrências possuem categoria, valor, frequência, início e data final opcional. Ao abrir a aba **Planejamento**, ocorrências vencidas são colocadas na fila de confirmação; somente **Confirmar gasto** cria a despesa e ela passa a fazer parte dos relatórios. **Ignorar** descarta aquela cobrança sem criar um lançamento. As recorrências são armazenadas localmente e a geração é executada quando o aplicativo está aberto, não em segundo plano.

Na aba **Relatórios**, é possível agrupar os dados por:

- Categoria
- Forma de pagamento
- Dia do mês

Os gráficos disponíveis são:

- Rosca
- Pizza
- Barras
- Linha
- Área
- Pareto

## Relatórios

A aba **Relatórios** apresenta os dados completos do período selecionado. O usuário pode filtrar por:

- Início e fim das datas.
- Este mês.
- Mês anterior.
- Todo o período.
- Valor mínimo e máximo.
- Categorias.
- Formas de pagamento.

Os relatórios incluem:

- Total de despesas do período.
- Quantidade de lançamentos.
- Evolução mensal.
- Gastos por categoria.
- Gastos por forma de pagamento.
- Forma de pagamento mais utilizada.
- Dias com maiores gastos.
- Ranking dos principais dias de gasto.
- Gráficos selecionáveis por categoria, pagamento, dia do mês ou tendência.
- Detalhamento dos lançamentos.

O relatório pode ser exportado nos formatos **CSV** e **PDF**.

## Gráficos disponíveis

- **Pizza:** ideal para visualizar a proporção dos gastos em poucas categorias.
- **Rosca:** facilita a leitura das partes do todo, mostrando valores e percentuais.
- **Barras:** permite comparar categorias, formas de pagamento ou dias.
- **Linha:** destaca a evolução dos gastos ao longo do tempo.
- **Área:** enfatiza o volume acumulado ao longo da série temporal.
- **Pareto:** organiza os maiores fatores primeiro e mostra o percentual acumulado.

## Histórico e filtros

O histórico permite localizar gastos por descrição, título, período, valor e categoria. Os resultados podem ser ordenados por data ou valor.

Cada lançamento mostra:

- Título e descrição.
- Categoria.
- Data.
- Valor.
- Forma de pagamento.
- Número de parcelas, quando aplicável.

## Categorias

As categorias podem ser criadas, editadas e arquivadas. Cada categoria possui:

- Nome.
- Cor.
- Ícone.
- Histórico associado.

Categorias arquivadas deixam de aparecer em novos lançamentos, mas continuam preservadas nos relatórios e no histórico.

## Cartões e faturas

A área **Cartões** permite:

- Cadastrar cartões.
- Editar cartões.
- Arquivar cartões.
- Registrar faturas pagas.
- Informar valor e data do pagamento.
- Visualizar pagamentos por mês ou em todo o período.

## Cadastro por voz

O aplicativo possui suporte ao reconhecimento de fala. A entrada por voz pode identificar:

- Valor.
- Título.
- Categoria conhecida.
- Datas como “hoje”, “ontem” ou datas por extenso.

O texto reconhecido é convertido em um rascunho que pode ser conferido antes do lançamento ser salvo.

## Sincronização

O aplicativo usa armazenamento local **Room** para registrar e editar dados mesmo sem conexão. Também pode sincronizar automaticamente ao iniciar ou retornar ao aplicativo, além de permitir uma sincronização manual nas configurações.

A sincronização pode:

- Enviar registros pendentes.
- Atualizar registros existentes.
- Buscar registros remotos em lotes.
- Informar quantas categorias, gastos, cartões e faturas foram sincronizados.

A sincronização requer uma configuração PostgreSQL válida. Consulte o guia específico em [`database/README.md`](database/README.md).

## Tecnologias

- Kotlin.
- Android SDK.
- Jetpack Compose.
- Material 3.
- Room.
- DataStore.
- ViewModel e coroutines.
- PostgreSQL JDBC.
- Android Keystore para proteção das credenciais.
- Android PdfDocument para exportação de PDF.

## Requisitos

- Android 8.0 ou superior (`API 26+`).
- Android Studio com suporte ao Kotlin e Gradle atualizados.
- JDK 21 para compilar o projeto.
- Conexão opcional com PostgreSQL para sincronização.

## Como compilar

1. Clone o repositório:

```bash
git clone https://github.com/janioofi/MinhasFinancas.git
cd MinhasFinancas
```

2. Abra o projeto no Android Studio.

3. Aguarde o Gradle sincronizar as dependências.

4. Execute o aplicativo em um emulador ou dispositivo físico.

Para compilar pela linha de comando no Windows:

```bat
gradlew.bat assembleDebug
```

Para executar os testes:

```bat
gradlew.bat testDebugUnitTest
```

Os artefatos gerados ficam em `app/build/outputs/apk/`.

## Configuração do PostgreSQL

Consulte [`database/README.md`](database/README.md) para:

- Criar usuários e schemas.
- Executar os scripts de inicialização.
- Aplicar migrações.
- Configurar a conexão TLS.
- Conectar o aplicativo ao banco.
- Entender os cuidados de segurança do acesso direto ao PostgreSQL.

## Segurança

- Credenciais são armazenadas por meio do Android Keystore.
- Senhas não ficam gravadas em arquivos-fonte.
- A sincronização deve usar contas PostgreSQL individuais e com permissões limitadas.
- O projeto não cria usuários, bancos ou estruturas remotas a partir do aplicativo.

## Estrutura principal

```text
app/src/main/java/com/janioofi/minhasfinancas/
├── MainActivity.kt       # Telas, gráficos, formulários e navegação
└── data/
    ├── Entities.kt       # Entidades Room e formas de pagamento
    ├── FinanceDao.kt     # Consultas e operações locais
    ├── FinanceDatabase.kt
    ├── FinanceRepository.kt
    ├── FinanceViewModel.kt
    ├── PostgresDirectClient.kt
    ├── AppSettings.kt
    └── VoiceExpenseParser.kt

database/
├── migrations/           # Migrações SQL
├── bootstrap_*.sql       # Scripts de provisionamento
└── README.md             # Guia PostgreSQL
```

## Licença

Adicione ao repositório a licença apropriada antes de distribuir publicamente o aplicativo.
