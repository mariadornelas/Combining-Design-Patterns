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

}
