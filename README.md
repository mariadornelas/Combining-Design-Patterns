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

São 16 dos 22 padrões da lista da disciplina. Não entraram: Abstract Factory, Bridge, Flyweight, Mediator, Prototype e Visitor.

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

## 3. Código principal

O roteiro da medição junta cinco padrões (Template Method, State, Strategy, Observer e a calibração usada pelo Command/Memento):

```java
public final Leitura medir() {
    estado.validarMedicao(id);                                // 0. State: pode medir?
    double bruto = fonte.getAsDouble();                       // 1. ler
    if (!Double.isFinite(bruto)) throw new IllegalStateException(...);
    double valor = converter(bruto) * ganho + offset;         // 2. converter e calibrar
    Leitura leitura = new Leitura(id, valor, estrategia.avaliar(valor));   // 3. avaliar
    for (Observador o : List.copyOf(observadores)) o.aoMedir(leitura);     // 4. avisar
    return leitura;
}
```

O Command desfaz usando o Memento, e se a execução falhar o sensor volta ao que era:

```java
public final void executar() {
    if (antes != null) throw new IllegalStateException("comando já executado");
    PontoRestauracao ponto = sensor.salvar();      // Memento
    try {
        aplicar();                                 // cada comando concreto faz a sua parte
    } catch (RuntimeException falha) {
        sensor.restaurar(ponto);
        throw falha;
    }
    antes = ponto;
}
public final void desfazer() {
    if (antes == null) throw new IllegalStateException("comando ainda não executado");
    sensor.restaurar(antes);
    antes = null;
}
```

A cadeia: cada elo trata ou repassa.

```java
public final void tratar(Leitura leitura) {
    if (aceita(leitura)) tratadas.add(leitura);
    else if (proximo != null) proximo.tratar(leitura);
}
// montagem: emergencia.encadear(plantao).encadear(arquivo);
```

Saída da demonstração (`main`):

```
== Medição geral ==
T-01: 27.0 -> NORMAL
P-01: 560.0 -> ALERTA
LEG-9: 45.5 -> NORMAL

== Calibrar T-01 (COMMAND + MEMENTO) e desfazer ==
calibrado: 55.0
desfeito:  27.0

== Desligar T-01 (STATE) ==
recusado: sensor T-01 está desligado

== Leitura crítica (OBSERVER + CHAIN) ==
T-01: CRITICO
Emergências: 1, alertas do plantão: 1
...
```

## 4. Decisões de projeto e limites (honestos)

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

## 5. Confusões comuns entre estes padrões

| Parecem iguais | Diferença |
|---|---|
| **Command × Memento** | o Command guarda o **pedido** e sabe desfazê-lo; o Memento guarda uma **foto** do objeto. Aqui andam juntos: o comando usa uma foto para desfazer |
| **State × Strategy** | os dois trocam um objeto que define o comportamento. No State o **próprio sensor** troca de estado (ligar/desligar); no Strategy **quem monta** o sensor escolhe a regra |
| **Decorator × Proxy × Adapter** | todos embrulham um objeto. O Decorator **acrescenta** algo e mantém a interface; o Proxy **controla o acesso** (aqui, a criação) e mantém a interface; o Adapter **muda a interface** |
| **Composite × Decorator** | o Decorator embrulha **um** objeto; o Composite agrupa **vários** |
| **Observer × Chain of Responsibility** | no Observer **todos** os interessados são avisados; na cadeia **só um** elo trata |
| **Factory Method × Template Method** | os dois usam subclasses que preenchem um passo; no Template Method o passo é parte de um roteiro, no Factory Method o passo **cria um objeto** |
| **Facade × Adapter** | a Facade **simplifica** um conjunto de classes; o Adapter **traduz** uma interface em outra |
| **Strategy × Template Method** | os dois variam um passo do algoritmo: o Template Method por **herança**, o Strategy por **composição** |

## 6. UML

- Diagrama de classes: [`docs/diagrama-classes.puml`](docs/diagrama-classes.puml) (imagem: `docs/diagrama-classes.png`), com os 16 padrões agrupados em pacotes.
- Diagrama de sequência: [`docs/diagrama-sequencia.puml`](docs/diagrama-sequencia.puml) (imagem: `docs/diagrama-sequencia.png`). Mostra, pela fachada, calibrar (Command + Memento), medir (Decorator, Template Method, State, Strategy, Observer e Chain) e desfazer.

Para gerar de novo: `plantuml -tpng docs/*.puml`.

## 7. Estrutura de pastas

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

## 8. Como executar

```bash
mvn test                      # roda os 143 testes
mvn compile exec:java         # roda a demonstração (main de SistemaSensores)
```

Requer JDK 17 e Maven 3.8+.

## 9. Testes (143, JUnit 5)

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

## 10. Verificação por mutação

Alterei um ponto do código por vez, rodei a suíte e restaurei o original, 115 vezes. A suíte ficou vermelha em 114. A outra era uma checagem redundante (`PainelOperacao.executar` com comando nulo), que removi do código (seção 4). Na etapa anterior, com 7 padrões, 4 mutações tinham passado sem falha (margens iguais e os limites das duas fábricas); os testes foram reforçados antes de acrescentar os outros padrões.

| Grupo | Mutações | Detectadas |
|---|---|---|
| Os 7 primeiros padrões + calibração (limites exclusivos, conversões, observadores, fábricas, decoradores, builder...) | 46 | 46 |
| State | 7 | 7 |
| Memento | 9 | 9 |
| Command | 12 | 11 (1 redundante, removida) |
| Chain of Responsibility | 9 | 9 |
| Composite | 6 | 6 |
| Iterator | 3 | 3 |
| Adapter | 5 | 5 |
| Proxy | 3 | 3 |
| Facade | 15 | 15 |

Mutações que **não** testei: as que fariam o programa travar (por exemplo, um iterador que nunca avança) e as que não mudam o comportamento (por exemplo, trocar `new Ligado()` por `this`, já que o estado não guarda dados).

## 11. Como estender

- **Novo tipo de sensor:** subclasse de `Sensor` (com `converter`) e de `FabricaSensor` (com `criar`).
- **Nova regra de alerta:** implemente `EstrategiaAlerta`.
- **Novo estado** (por exemplo, "em manutenção"): implemente `EstadoSensor`. O sensor e o Memento não mudam.
- **Novo comando:** estenda `ComandoComMemento` e implemente `aplicar()`; o desfazer vem pronto.
- **Novo elo de alerta:** estenda `ManipuladorAlerta` e escolha a posição na cadeia.
- **Novo observador, decorador ou componente de grupo:** implemente `Observador`, estenda `MedidorDecorador` ou implemente `Componente`.
- **Outros padrões da lista** (Mediator, Visitor, Prototype...): acrescente como novas classes aninhadas; os 16 atuais não precisam mudar.
