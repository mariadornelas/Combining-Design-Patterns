package com.faculdade.sensor;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;

public final class SistemaSensores {
    private SistemaSensores() { }

    public enum Nivel { NORMAL, ALERTA, CRITICO }

    public record Leitura(String sensorId, double valor, Nivel nivel) { }

    public interface Medidor {
        String id();
        Leitura medir();
    }

    // SINGLETON
    /** Só existe UM registro de sensores no sistema. */
    public static final class RegistroSensores {

        private static final class Holder {
            static final RegistroSensores INSTANCIA = new RegistroSensores();
        }

        private final Map<String, Sensor> sensores = new LinkedHashMap<>();

        private RegistroSensores() { }

        public static RegistroSensores getInstance() {
            return Holder.INSTANCIA;
        }

        public void registrar(Sensor sensor) {
            Objects.requireNonNull(sensor, "sensor não pode ser nulo");
            if (sensores.putIfAbsent(sensor.id(), sensor) != null) {
                throw new IllegalArgumentException("já existe um sensor com o id: " + sensor.id());
            }
        }

        public Optional<Sensor> buscar(String id) {
            return Optional.ofNullable(sensores.get(id));
        }

        public int total() {
            return sensores.size();
        }

        public void limpar() {
            sensores.clear();
        }
    }

    // STRATEGY
    public interface EstrategiaAlerta {
        Nivel avaliar(double valor);
    }

    public static final class LimitesFixos implements EstrategiaAlerta {
        private final double alerta;
        private final double critico;

        public LimitesFixos(double alerta, double critico) {
            if (!Double.isFinite(alerta) || !Double.isFinite(critico) || !(alerta < critico)) {
                throw new IllegalArgumentException("é preciso alerta < crítico, ambos finitos");
            }
            this.alerta = alerta;
            this.critico = critico;
        }

        @Override
        public Nivel avaliar(double valor) {
            if (valor >= critico) return Nivel.CRITICO;
            if (valor >= alerta) return Nivel.ALERTA;
            return Nivel.NORMAL;
        }
    }

    public static final class MargemSobreReferencia implements EstrategiaAlerta {
        private final double referencia;
        private final double margemAlerta;
        private final double margemCritica;

        public MargemSobreReferencia(double referencia, double margemAlerta, double margemCritica) {
            if (!Double.isFinite(referencia) || !Double.isFinite(margemAlerta)
                    || !Double.isFinite(margemCritica) || !(0 < margemAlerta && margemAlerta < margemCritica)) {
                throw new IllegalArgumentException("é preciso 0 < margem de alerta < margem crítica");
            }
            this.referencia = referencia;
            this.margemAlerta = margemAlerta;
            this.margemCritica = margemCritica;
        }

        @Override
        public Nivel avaliar(double valor) {
            double distancia = Math.abs(valor - referencia);
            if (distancia >= margemCritica) return Nivel.CRITICO;
            if (distancia >= margemAlerta) return Nivel.ALERTA;
            return Nivel.NORMAL;
        }
    }

    // OBSERVER
    public interface Observador {
        void aoMedir(Leitura leitura);
    }

    public static final class Alarme implements Observador {
        private final List<Leitura> disparos = new ArrayList<>();

        @Override
        public void aoMedir(Leitura leitura) {
            if (leitura.nivel() == Nivel.CRITICO) {
                disparos.add(leitura);
            }
        }

        public List<Leitura> disparos() {
            return Collections.unmodifiableList(disparos);
        }
    }

    // STATE
    /** O comportamento do sensor muda conforme o estado em que ele está. */
    public interface EstadoSensor {
        void validarMedicao(String sensorId);

        EstadoSensor ligar();

        EstadoSensor desligar();

        String nome();
    }

    public static final class Ligado implements EstadoSensor {
        @Override
        public void validarMedicao(String sensorId) {
            // pode medir
        }

        @Override
        public EstadoSensor ligar() {
            return this;
        }

        @Override
        public EstadoSensor desligar() {
            return new Desligado();
        }

        @Override
        public String nome() {
            return "LIGADO";
        }
    }

    public static final class Desligado implements EstadoSensor {
        @Override
        public void validarMedicao(String sensorId) {
            throw new IllegalStateException("sensor " + sensorId + " está desligado");
        }

        @Override
        public EstadoSensor ligar() {
            return new Ligado();
        }

        @Override
        public EstadoSensor desligar() {
            return this;
        }

        @Override
        public String nome() {
            return "DESLIGADO";
        }
    }

    // MEMENTO
    public interface PontoRestauracao { }

    // TEMPLATE METHOD

    public abstract static class Sensor implements Medidor {
        private final String id;
        private final EstrategiaAlerta estrategia;
        private final DoubleSupplier fonte;
        private final List<Observador> observadores = new ArrayList<>();
        private double ganho = 1.0;
        private double offset = 0.0;
        private EstadoSensor estado = new Ligado();

        protected Sensor(String id, EstrategiaAlerta estrategia, DoubleSupplier fonte) {
            Objects.requireNonNull(id, "id não pode ser nulo");
            if (id.isBlank()) {
                throw new IllegalArgumentException("id não pode ser vazio");
            }
            this.id = id;
            this.estrategia = Objects.requireNonNull(estrategia, "estratégia não pode ser nula");
            this.fonte = Objects.requireNonNull(fonte, "fonte não pode ser nula");
        }

        @Override
        public final Leitura medir() {
            estado.validarMedicao(id);                                // 0. State: pode medir?
            double bruto = fonte.getAsDouble();                       // 1. ler
            if (!Double.isFinite(bruto)) {
                throw new IllegalStateException("leitura inválida do sensor " + id + ": " + bruto);
            }
            double valor = converter(bruto) * ganho + offset;         // 2. converter (muda por tipo) e calibrar
            Leitura leitura = new Leitura(id, valor, estrategia.avaliar(valor));   // 3. avaliar
            for (Observador o : List.copyOf(observadores)) {          // 4. avisar
                o.aoMedir(leitura);
            }
            return leitura;
        }

        protected abstract double converter(double bruto);

        public void adicionarObservador(Observador observador) {
            observadores.add(Objects.requireNonNull(observador, "observador não pode ser nulo"));
        }

        public void removerObservador(Observador observador) {
            observadores.remove(observador);
        }

        public void calibrar(double novoGanho, double novoOffset) {
            if (!Double.isFinite(novoGanho) || !Double.isFinite(novoOffset)) {
                throw new IllegalArgumentException("ganho e offset devem ser finitos");
            }
            if (novoGanho <= 0) {
                throw new IllegalArgumentException("o ganho deve ser positivo");
            }
            this.ganho = novoGanho;
            this.offset = novoOffset;
        }

        public void ligar() {
            estado = estado.ligar();
        }

        public void desligar() {
            estado = estado.desligar();
        }

        public EstadoSensor estado() {
            return estado;
        }

        public double ganho() {
            return ganho;
        }

        public double offset() {
            return offset;
        }

        // Memento (Originator)

        public PontoRestauracao salvar() {
            return new Foto(this);
        }

        public void restaurar(PontoRestauracao ponto) {
            Objects.requireNonNull(ponto, "ponto não pode ser nulo");
            if (!(ponto instanceof Foto foto)) {
                throw new IllegalArgumentException("ponto de restauração desconhecido");
            }
            if (foto.dono != this) {
                throw new IllegalArgumentException("o ponto pertence a outro sensor: " + foto.dono.id);
            }
            this.ganho = foto.ganho;
            this.offset = foto.offset;
            this.estado = foto.estado;
        }

        @Override
        public String id() {
            return id;
        }

        /** Memento concreto */
        private static final class Foto implements PontoRestauracao {
            private final Sensor dono;
            private final double ganho;
            private final double offset;
            private final EstadoSensor estado;

            private Foto(Sensor s) {
                this.dono = s;
                this.ganho = s.ganho;
                this.offset = s.offset;
                this.estado = s.estado;
            }
        }
    }

    public static final class SensorTemperatura extends Sensor {
        public SensorTemperatura(String id, EstrategiaAlerta estrategia, DoubleSupplier fonte) {
            super(id, estrategia, fonte);
        }

        @Override
        protected double converter(double kelvin) {
            return kelvin - 273.15;
        }
    }

    public static final class SensorPressao extends Sensor {
        public SensorPressao(String id, EstrategiaAlerta estrategia, DoubleSupplier fonte) {
            super(id, estrategia, fonte);
        }

        @Override
        protected double converter(double bar) {
            return bar * 100.0;
        }
    }

    // FACTORY METHOD
    public abstract static class FabricaSensor {
        private final DoubleSupplier fonte;

        protected FabricaSensor(DoubleSupplier fonte) {
            this.fonte = Objects.requireNonNull(fonte, "fonte não pode ser nula");
        }

        /** Cria o sensor e já o registra no {@link RegistroSensores}. */
        public final Sensor nova(String id) {
            Sensor sensor = criar(id, fonte);       // factory method
            RegistroSensores.getInstance().registrar(sensor);
            return sensor;
        }

        protected abstract Sensor criar(String id, DoubleSupplier fonte);
    }

    public static final class FabricaTemperatura extends FabricaSensor {
        public FabricaTemperatura(DoubleSupplier fonte) {
            super(fonte);
        }

        @Override
        protected Sensor criar(String id, DoubleSupplier fonte) {
            return new SensorTemperatura(id, new LimitesFixos(70, 90), fonte);
        }
    }

    public static final class FabricaPressao extends FabricaSensor {
        public FabricaPressao(DoubleSupplier fonte) {
            super(fonte);
        }

        @Override
        protected Sensor criar(String id, DoubleSupplier fonte) {
            return new SensorPressao(id, new MargemSobreReferencia(500, 50, 100), fonte);
        }
    }

    // DECORATOR
    public abstract static class MedidorDecorador implements Medidor {
        protected final Medidor interno;

        protected MedidorDecorador(Medidor interno) {
            this.interno = Objects.requireNonNull(interno, "medidor não pode ser nulo");
        }

        @Override
        public String id() {
            return interno.id();
        }
    }

    public static final class Arredondado extends MedidorDecorador {
        private final int casas;

        public Arredondado(Medidor interno, int casas) {
            super(interno);
            if (casas < 0) {
                throw new IllegalArgumentException("casas não pode ser negativo");
            }
            this.casas = casas;
        }

        @Override
        public Leitura medir() {
            Leitura l = interno.medir();
            double arredondado = BigDecimal.valueOf(l.valor()).setScale(casas, RoundingMode.HALF_UP).doubleValue();
            return new Leitura(l.sensorId(), arredondado, l.nivel());
        }
    }

    public static final class ComHistorico extends MedidorDecorador {
        private final List<Leitura> historico = new ArrayList<>();

        public ComHistorico(Medidor interno) {
            super(interno);
        }

        @Override
        public Leitura medir() {
            Leitura l = interno.medir();
            historico.add(l);
            return l;
        }

        public List<Leitura> historico() {
            return Collections.unmodifiableList(historico);
        }
    }

    // BUILDER
    /** Monta a cadeia de decoradores passo a passo: {@code de(sensor).arredondado(2).comHistorico().construir()}. */
    public static final class ConstrutorMedidor {
        private Medidor atual;

        private ConstrutorMedidor(Medidor base) {
            this.atual = base;
        }

        public static ConstrutorMedidor de(Medidor base) {
            return new ConstrutorMedidor(Objects.requireNonNull(base, "medidor base não pode ser nulo"));
        }

        public ConstrutorMedidor arredondado(int casas) {
            atual = new Arredondado(atual, casas);
            return this;
        }

        public ConstrutorMedidor comHistorico() {
            atual = new ComHistorico(atual);
            return this;
        }

        public Medidor construir() {
            return atual;
        }
    }

    // ITERATOR
    /** Percorre uma lista de medidores, um de cada vez, sem expor a estrutura que os guarda. */
    public static final class IteradorMedidores implements Iterator<Medidor> {
        private final List<Medidor> itens;
        private int posicao = 0;

        IteradorMedidores(List<Medidor> itens) {
            this.itens = List.copyOf(itens);
        }

        @Override
        public boolean hasNext() {
            return posicao < itens.size();
        }

        @Override
        public Medidor next() {
            if (!hasNext()) {
                throw new NoSuchElementException("não há mais medidores");
            }
            return itens.get(posicao++);
        }
    }

    // COMPOSITE
    /** Tratamos um sensor sozinho e um grupo de sensores do mesmo jeito. */
    public interface Componente extends Iterable<Medidor> {
        /** Mede tudo o que há neste componente. */
        List<Leitura> coletar();
    }

    public static final class FolhaSensor implements Componente {
        private final Medidor medidor;

        public FolhaSensor(Medidor medidor) {
            this.medidor = Objects.requireNonNull(medidor, "medidor não pode ser nulo");
        }

        @Override
        public List<Leitura> coletar() {
            return List.of(medidor.medir());
        }

        @Override
        public Iterator<Medidor> iterator() {
            return new IteradorMedidores(List.of(medidor));
        }
    }

    public static final class GrupoSensores implements Componente {
        private final String nome;
        private final List<Componente> filhos = new ArrayList<>();

        public GrupoSensores(String nome) {
            Objects.requireNonNull(nome, "nome não pode ser nulo");
            if (nome.isBlank()) {
                throw new IllegalArgumentException("nome não pode ser vazio");
            }
            this.nome = nome;
        }

        public void adicionar(Componente componente) {
            Objects.requireNonNull(componente, "componente não pode ser nulo");
            if (componente == this) {
                throw new IllegalArgumentException("um grupo não pode conter a si mesmo");
            }
            filhos.add(componente);
        }

        @Override
        public List<Leitura> coletar() {
            List<Leitura> leituras = new ArrayList<>();
            for (Componente filho : filhos) {
                leituras.addAll(filho.coletar());
            }
            return leituras;
        }

        @Override
        public Iterator<Medidor> iterator() {
            List<Medidor> todos = new ArrayList<>();
            for (Componente filho : filhos) {
                for (Medidor m : filho) {
                    todos.add(m);
                }
            }
            return new IteradorMedidores(todos);
        }

        public String nome() {
            return nome;
        }
    }

    // ADAPTER
    /** Interface de um equipamento antigo, que não podemos mudar */
    public interface SensorLegado {
        String codigo();

        int lerCentesimosDeCelsius();
    }

    public static final class AdaptadorLegado implements Medidor {
        private final SensorLegado legado;
        private final EstrategiaAlerta estrategia;

        public AdaptadorLegado(SensorLegado legado, EstrategiaAlerta estrategia) {
            this.legado = Objects.requireNonNull(legado, "sensor legado não pode ser nulo");
            this.estrategia = Objects.requireNonNull(estrategia, "estratégia não pode ser nula");
        }

        @Override
        public String id() {
            return legado.codigo();
        }

        @Override
        public Leitura medir() {
            int centesimos = legado.lerCentesimosDeCelsius();
            if (centesimos == Integer.MIN_VALUE) {
                throw new IllegalStateException("falha na leitura do sensor legado " + id());
            }
            double valor = centesimos / 100.0;
            return new Leitura(id(), valor, estrategia.avaliar(valor));
        }
    }

    // PROXY
    /** Proxy virtual: só cria o medidor de verdade (que pode ser caro) na primeira medição. */
    public static final class ProxyPreguicoso implements Medidor {
        private final String id;
        private final Supplier<Medidor> criador;
        private Medidor real;

        public ProxyPreguicoso(String id, Supplier<Medidor> criador) {
            Objects.requireNonNull(id, "id não pode ser nulo");
            if (id.isBlank()) {
                throw new IllegalArgumentException("id não pode ser vazio");
            }
            this.id = id;
            this.criador = Objects.requireNonNull(criador, "criador não pode ser nulo");
        }

        @Override
        public String id() {
            return id;
        }

        @Override
        public Leitura medir() {
            if (real == null) {
                real = Objects.requireNonNull(criador.get(), "o criador devolveu um medidor nulo");
            }
            return real.medir();
        }
    }

    // COMMAND (+ MEMENTO)
    /** Um pedido transformado em objeto */
    public interface Comando {
        void executar();

        void desfazer();
    }

    public abstract static class ComandoComMemento implements Comando {
        protected final Sensor sensor;
        private PontoRestauracao antes;

        protected ComandoComMemento(Sensor sensor) {
            this.sensor = Objects.requireNonNull(sensor, "sensor não pode ser nulo");
        }

        @Override
        public final void executar() {
            if (antes != null) {
                throw new IllegalStateException("comando já executado");
            }
            PontoRestauracao ponto = sensor.salvar();
            try {
                aplicar();
            } catch (RuntimeException falha) {
                sensor.restaurar(ponto);
                throw falha;
            }
            antes = ponto;
        }

        @Override
        public final void desfazer() {
            if (antes == null) {
                throw new IllegalStateException("comando ainda não executado");
            }
            sensor.restaurar(antes);
            antes = null;
        }

        protected abstract void aplicar();
    }

    public static final class ComandoCalibrar extends ComandoComMemento {
        private final double ganho;
        private final double offset;

        public ComandoCalibrar(Sensor sensor, double ganho, double offset) {
            super(sensor);
            this.ganho = ganho;
            this.offset = offset;
        }

        @Override
        protected void aplicar() {
            sensor.calibrar(ganho, offset);
        }
    }

    public static final class ComandoLigarDesligar extends ComandoComMemento {
        private final boolean ligar;

        public ComandoLigarDesligar(Sensor sensor, boolean ligar) {
            super(sensor);
            this.ligar = ligar;
        }

        @Override
        protected void aplicar() {
            if (ligar) {
                sensor.ligar();
            } else {
                sensor.desligar();
            }
        }
    }

    public static final class PainelOperacao {
        private final Deque<Comando> feitos = new ArrayDeque<>();

        public void executar(Comando comando) {
            comando.executar();       // comando nulo já falha aqui, antes de entrar na pilha
            feitos.addLast(comando);
        }

        public boolean desfazer() {
            Comando ultimo = feitos.pollLast();
            if (ultimo == null) {
                return false;
            }
            try {
                ultimo.desfazer();
            } catch (RuntimeException falha) {
                feitos.addLast(ultimo);         // não perde o comando se o desfazer falhar
                throw falha;
            }
            return true;
        }

        public int tamanho() {
            return feitos.size();
        }
    }

    // CHAIN OD RESPONSIBILITY
    public abstract static class ManipuladorAlerta {
        private ManipuladorAlerta proximo;
        private final List<Leitura> tratadas = new ArrayList<>();

        public ManipuladorAlerta encadear(ManipuladorAlerta proximo) {
            this.proximo = Objects.requireNonNull(proximo, "próximo elo não pode ser nulo");
            return proximo;
        }

        public final void tratar(Leitura leitura) {
            if (aceita(leitura)) {
                tratadas.add(leitura);
            } else if (proximo != null) {
                proximo.tratar(leitura);
            }
        }

        protected abstract boolean aceita(Leitura leitura);

        public List<Leitura> tratadas() {
            return Collections.unmodifiableList(tratadas);
        }
    }

    public static final class EquipeEmergencia extends ManipuladorAlerta {
        @Override
        protected boolean aceita(Leitura leitura) {
            return leitura.nivel() == Nivel.CRITICO;
        }
    }

    public static final class OperadorPlantao extends ManipuladorAlerta {
        @Override
        protected boolean aceita(Leitura leitura) {
            return leitura.nivel() == Nivel.ALERTA;
        }
    }

    public static final class ArquivoGeral extends ManipuladorAlerta {
        @Override
        protected boolean aceita(Leitura leitura) {
            return true;
        }
    }

    public static final class EncaminhadorAlertas implements Observador {
        private final ManipuladorAlerta inicio;

        public EncaminhadorAlertas(ManipuladorAlerta inicio) {
            this.inicio = Objects.requireNonNull(inicio, "início da cadeia não pode ser nulo");
        }

        @Override
        public void aoMedir(Leitura leitura) {
            inicio.tratar(leitura);
        }
    }

    // FACADE
    public static final class CentralMonitoramento {
        private final GrupoSensores todos = new GrupoSensores("planta");
        private final Map<String, Medidor> medidores = new LinkedHashMap<>();
        private final PainelOperacao painel = new PainelOperacao();
        private final EquipeEmergencia emergencia = new EquipeEmergencia();
        private final OperadorPlantao plantao = new OperadorPlantao();
        private final ArquivoGeral arquivo = new ArquivoGeral();
        private final EncaminhadorAlertas encaminhador;

        public CentralMonitoramento() {
            emergencia.encadear(plantao).encadear(arquivo);
            this.encaminhador = new EncaminhadorAlertas(emergencia);
        }

        public void adicionarTemperatura(String id, DoubleSupplier fonte) {
            incluir(new FabricaTemperatura(fonte).nova(id));
        }

        public void adicionarPressao(String id, DoubleSupplier fonte) {
            incluir(new FabricaPressao(fonte).nova(id));
        }

        public void adicionarLegado(SensorLegado legado, EstrategiaAlerta estrategia) {
            Medidor adaptado = new AdaptadorLegado(legado, estrategia);
            if (medidores.containsKey(adaptado.id())) {
                throw new IllegalArgumentException("já existe um sensor com o id: " + adaptado.id());
            }
            guardar(adaptado);
        }

        public Leitura medir(String id) {
            return medidor(id).medir();
        }

        public List<Leitura> medirTudo() {
            return todos.coletar();
        }

        public void calibrar(String id, double ganho, double offset) {
            painel.executar(new ComandoCalibrar(sensor(id), ganho, offset));
        }

        public void ligar(String id) {
            painel.executar(new ComandoLigarDesligar(sensor(id), true));
        }

        public void desligar(String id) {
            painel.executar(new ComandoLigarDesligar(sensor(id), false));
        }

        public boolean desfazer() {
            return painel.desfazer();
        }

        public List<Leitura> emergencias() {
            return emergencia.tratadas();
        }

        public List<Leitura> alertas() {
            return plantao.tratadas();
        }

        public List<Leitura> arquivadas() {
            return arquivo.tratadas();
        }

        private void incluir(Sensor sensor) {
            sensor.adicionarObservador(encaminhador);
            guardar(ConstrutorMedidor.de(sensor).arredondado(1).comHistorico().construir());
        }

        private void guardar(Medidor medidor) {
            medidores.put(medidor.id(), medidor);
            todos.adicionar(new FolhaSensor(medidor));
        }

        private Medidor medidor(String id) {
            Medidor m = medidores.get(id);
            if (m == null) {
                throw new IllegalArgumentException("sensor desconhecido: " + id);
            }
            return m;
        }

        private Sensor sensor(String id) {
            medidor(id);
            return RegistroSensores.getInstance().buscar(id).orElseThrow(
                    () -> new IllegalArgumentException("o sensor " + id + " não aceita comandos"));
        }
    }

    // MAIN
    public static void main(String[] args) {
        CentralMonitoramento central = new CentralMonitoramento();
        double[] kelvin = {300.15, 300.15, 300.15, 370.0};
        int[] i = {0};
        central.adicionarTemperatura("T-01", () -> kelvin[Math.min(i[0]++, kelvin.length - 1)]);
        central.adicionarPressao("P-01", () -> 5.6);
        central.adicionarLegado(new SensorLegado() {
            public String codigo() { return "LEG-9"; }
            public int lerCentesimosDeCelsius() { return 4550; }
        }, new LimitesFixos(70, 90));

        System.out.println("== Medição geral ==");
        central.medirTudo().forEach(l -> System.out.println(l.sensorId() + ": " + l.valor() + " -> " + l.nivel()));

        System.out.println("\n== Calibrar T-01 (COMMAND + MEMENTO) e desfazer ==");
        central.calibrar("T-01", 2.0, 1.0);
        System.out.println("calibrado: " + central.medir("T-01").valor());
        central.desfazer();
        System.out.println("desfeito:  " + central.medir("T-01").valor());

        System.out.println("\n== Desligar T-01 (STATE) ==");
        central.desligar("T-01");
        try {
            central.medir("T-01");
        } catch (IllegalStateException e) {
            System.out.println("recusado: " + e.getMessage());
        }
        central.desfazer();

        System.out.println("\n== Leitura crítica (OBSERVER + CHAIN) ==");
        System.out.println("T-01: " + central.medir("T-01").nivel());
        System.out.println("Emergências: " + central.emergencias().size() + ", alertas do plantão: " + central.alertas().size());

        System.out.println("\n== Proxy preguiçoso (PROXY) ==");
        ProxyPreguicoso proxy = new ProxyPreguicoso("T-99", () -> {
            System.out.println("(criando o medidor de verdade...)");
            return new SensorTemperatura("T-99", new LimitesFixos(70, 90), () -> 310.15);
        });
        System.out.println("id sem criar nada: " + proxy.id());
        System.out.println("primeira medição:  " + proxy.medir().valor());

        System.out.println("\n== Percorrendo com ITERATOR (COMPOSITE) ==");
        GrupoSensores area = new GrupoSensores("área 1");
        area.adicionar(new FolhaSensor(proxy));
        for (Medidor m : area) {
            System.out.println("medidor: " + m.id());
        }
    }
}
