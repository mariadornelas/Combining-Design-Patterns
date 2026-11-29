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
}
