# 16 padrões em um arquivo só — Sistema de Sensores

Projeto acadêmico em Java 17 que junta **16 padrões de projeto** em **um único arquivo**
(`SistemaSensores.java`), no tema de sensores industriais. Cada padrão é uma classe aninhada, na versão mais simples possível.
Pacote: `com.faculdade.sensor`.

## 1. Os padrões e onde estão

| # | Padrão | Tipo | Onde está no código | Para que serve aqui |
|---|---|---|---|---|
| 1 | **Singleton** | criação | `RegistroSensores` | existe um único registro de sensores |
| 2 | **Factory Method** | criação | `FabricaSensor` (`criar`) + `FabricaTemperatura`, `FabricaPressao` | cada fábrica decide qual sensor nasce |
| 3 | **Builder** | criação | `ConstrutorMedidor` | monta a cadeia de decoradores passo a passo |
| 4 | **Decorator** | estrutura | `MedidorDecorador`, `Arredondado`, `ComHistorico` | acrescenta comportamento a um medidor sem mudá-lo |
| 5 | **Composite** | estrutura | `Componente`, `FolhaSensor`, `GrupoSensores` | um sensor e um grupo de sensores são tratados do mesmo jeito |
| 6 | **Adapter** | estrutura | `SensorLegado`, `AdaptadorLegado` | faz um equipamento antigo "falar" a interface `Medidor` |
| 7 | **Proxy** | estrutura | `ProxyPreguicoso` | só cria o medidor de verdade na primeira medição |
| 8 | **Facade** | estrutura | `CentralMonitoramento` | uma porta de entrada simples para o sistema todo |
| 9 | **Template Method** | comportamento | `Sensor.medir()` (final) + `converter` (abstrato) | o roteiro da medição é fixo; só a conversão muda |
| 10 | **Strategy** | comportamento | `EstrategiaAlerta`, `LimitesFixos`, `MargemSobreReferencia` | a regra que transforma valor em nível é trocável |
| 11 | **Observer** | comportamento | `Observador`, `Alarme`, `Sensor.adicionarObservador` | quem quiser é avisado a cada medição |
| 12 | **State** | comportamento | `EstadoSensor`, `Ligado`, `Desligado` | o sensor desligado se comporta diferente do ligado |
| 13 | **Memento** | comportamento | `PontoRestauracao`, `Sensor.salvar/restaurar` (foto privada) | guarda a configuração do sensor sem expô-la |
| 14 | **Command** | comportamento | `Comando`, `ComandoComMemento`, `ComandoCalibrar`, `ComandoLigarDesligar`, `PainelOperacao` | calibrar e ligar/desligar viram objetos que sabem desfazer |
| 15 | **Chain of Responsibility** | comportamento | `ManipuladorAlerta`, `EquipeEmergencia`, `OperadorPlantao`, `ArquivoGeral` | cada leitura vai para o elo certo da cadeia |
| 16 | **Iterator** | comportamento | `IteradorMedidores` (usado por `Componente`) | percorre os medidores de um grupo, um de cada vez |

## 2. Como os padrões se conectam

```
CentralMonitoramento (FACADE)
 ├─ adicionarTemperatura/Pressao
 │    ├─ FabricaTemperatura.nova(id)        FACTORY METHOD
 │    │     ├─ cria SensorTemperatura       TEMPLATE METHOD
 │    │     └─ registra em RegistroSensores SINGLETON
 │    ├─ sensor.adicionarObservador(...)    OBSERVER  → EncaminhadorAlertas → cadeia (CHAIN)
 │    └─ ConstrutorMedidor (BUILDER) → Arredondado → ComHistorico (DECORATOR)
 ├─ adicionarLegado → AdaptadorLegado       ADAPTER
 ├─ medirTudo → GrupoSensores.coletar()     COMPOSITE  (grupo.iterator() → ITERATOR)
 ├─ calibrar/ligar/desligar → PainelOperacao → ComandoComMemento   COMMAND
 │        └─ Sensor.salvar()/restaurar()    MEMENTO
 └─ desfazer

Sensor.medir()  (TEMPLATE METHOD)
   0. estado.validarMedicao(id)       STATE (desligado não mede)
   1. lê a fonte
   2. converter(bruto) * ganho + offset
   3. estrategia.avaliar(valor)       STRATEGY
   4. avisa os observadores           OBSERVER

ProxyPreguicoso: à parte, protege a criação de um Medidor caro (PROXY)
```

## 3. Decisões de projeto e limites

- **Tudo em um arquivo, por pedido da atividade.** Em um projeto real cada classe ficaria em seu próprio arquivo; aqui são classes `static` aninhadas dentro de `SistemaSensores` (que tem construtor privado e serve só de "pasta").
- **Versões básicas dos padrões.** Cada um está no mínimo para ser reconhecível; nenhum é uma implementação completa.
- **Singleton:** técnica do "holder" (criação preguiçosa e segura entre threads), mas o **estado** do registro **não é thread-safe**. O singleton é compartilhado entre os testes, por isso o `@BeforeEach` chama `limpar()`. Como o registro é único, duas `CentralMonitoramento` não podem ter sensores com o mesmo id.
- **Template Method:** `medir` é `final`. Leitura não finita (NaN, infinito) lança `IllegalStateException` e nenhum observador é avisado.
- **Strategy:** a estratégia é passada no construtor do sensor; as fábricas escolhem uma padrão (temperatura 70/90 °C; pressão: referência 500 kPa, margens 50/100).
- **Observer:** versão síncrona. Se um observador lançar exceção, a medição falha e os seguintes não são avisados. A lista é copiada antes de avisar.
- **State:** só dois estados (ligado e desligado), sem estado intermediário. Os estados não guardam dados, por isso podem ser guardados direto na foto do Memento.
- **Memento:** a foto é privada, imutável e só vale para o sensor que a criou (comparação por identidade). Guarda ganho, offset e estado; **não** guarda as leituras já feitas nem os observadores.
- **Command:** `ComandoComMemento` só desfaz o que o sensor guarda na foto. Comando que falha na execução deixa o sensor como estava e **não** fica marcado como executado. O `PainelOperacao` não tem limite de histórico, então a pilha cresce enquanto houver comandos. Executar duas vezes o mesmo comando sem desfazer é recusado.
- **Chain of Responsibility:** só um elo trata cada leitura (o primeiro que aceitar). A ordem da cadeia importa (há teste). Não há proteção contra cadeias circulares.
- **Composite:** só impede um grupo de conter **a si mesmo**; ciclos mais longos (A dentro de B dentro de A) não são detectados e causariam estouro de pilha. Se um sensor do grupo falhar, `coletar()` inteiro falha.
- **Iterator:** versão simples e "foto do momento": o iterador percorre uma cópia da lista de medidores feita quando ele foi criado, e não permite remover.
- **Adapter:** a falha do equipamento legado (`Integer.MIN_VALUE`) vira `IllegalStateException`. O legado não é um `Sensor`: **não tem observadores, estado nem calibração**, então não passa pela cadeia de alertas nem aceita comandos (há testes para isso).
- **Proxy:** versão "virtual" (criação preguiçosa). Se a criação falhar, o erro não é guardado e a próxima medição tenta de novo. Não é thread-safe.
- **Facade:** a `CentralMonitoramento` deixa de fora de propósito muita coisa (histórico dos decoradores, outros observadores, estratégias personalizadas). Para isso, use as classes por baixo.
- **Decorator:** o `Arredondado` não recalcula o nível. A ordem dos decoradores importa.
- **Builder:** versão simplificada, um construtor "fluente" de cadeia de decoradores.
- **Não é thread-safe.**
- **Maven não foi executado neste ambiente.** Compilei com `javac` e rodei os testes com o JUnit Console. O `pom.xml` segue o mesmo modelo dos outros projetos da série.
- **A verificação por mutação revelou uma checagem redundante**, removida do código: a de "comando nulo" em `PainelOperacao.executar` (um comando nulo já falha ao ser executado, antes de entrar na pilha). O teste `comandoNuloDeveSerRecusado` continua valendo.

## 4. UML

- Diagrama de classes: (imagem: `docs/diagrama-classes.png`), com os 16 padrões agrupados em pacotes.
- Diagrama de sequência: (imagem: `docs/diagrama-sequencia.png`). Mostra, pela fachada, calibrar (Command + Memento), medir (Decorator, Template Method, State, Strategy, Observer e Chain) e desfazer.

## 5. Estrutura de pastas

```
padroes-em-um-arquivo/
├── pom.xml
├── README.md
├── docs/
│   ├── diagrama-classes.puml / .png
│   └── diagrama-sequencia.puml / .png
└── src/
    ├── main/java/com/faculdade/sensor/
    │   └── SistemaSensores.java        <- os 16 padrões
    └── test/java/com/faculdade/sensor/
        └── SistemaSensoresTest.java    <- todos os testes (uma classe @Nested por padrão)
```

## 6. Como executar

```bash
mvn test                      # roda os 143 testes
mvn compile exec:java         # roda a demonstração (main de SistemaSensores)
```

Requer JDK 17 e Maven 3.8+.

## 7. Testes (143, JUnit 5)

Um arquivo, com uma classe `@Nested` por padrão (ou grupo):

| Grupo | Testes | O que prova |
|---|---|---|
| Singleton | 8 | mesma instância, construtor privado, registrar/buscar, id duplicado recusado |
| Strategy | 5 | níveis com limites inclusivos nas duas estratégias, validações |
| Template Method | 7 | conversões, `medir` final, leitura inválida não avisa ninguém |
| Factory Method | 9 | cada fábrica cria o tipo certo, registra e usa os limites certos; fábrica nova sem mudar nada |
| Observer | 7 | todos avisados em ordem, remoção (inclusive durante o aviso), alarme só com críticas |
| Decorator | 9 | arredondamento, histórico, empilhamento, sensor original intocado |
| Builder | 5 | monta na ordem pedida, ordem inversa muda o resultado, validações |
| State | 7 | desligado não mede, não lê a fonte nem avisa observadores; transições |
| Calibração | 4 | ganho/offset aplicados depois da conversão, valores inválidos recusados |
| Memento | 9 | restaura todos os campos, foto reutilizável, foto de outro sensor/nula/desconhecida recusada, foto privada e imutável |
| Command | 18 | executar/desfazer, duplo executar e desfazer sem executar recusados, falha restaura o sensor, painel desfaz em ordem inversa |
| Chain of Responsibility | 11 | cada leitura vai para o elo certo, só um trata, ordem importa, integração com o sensor |
| Composite | 7 | coleta em ordem, grupos aninhados, grupo não contém a si mesmo |
| Iterator | 7 | percorre grupos aninhados, fim lança exceção, foto do momento, sem remover |
| Adapter | 8 | conversão, falha do legado, nível pela estratégia, funciona com decoradores |
| Proxy | 6 | não cria antes de medir, cria uma vez só, falha na criação não é guardada |
| Facade | 15 | cadastro, medição, calibrar/desfazer, ligar/desligar, alertas, erros, legado sem comandos |
| Integração | 1 | os padrões básicos trabalhando juntos |
