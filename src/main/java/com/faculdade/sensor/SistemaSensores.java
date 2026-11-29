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
}
