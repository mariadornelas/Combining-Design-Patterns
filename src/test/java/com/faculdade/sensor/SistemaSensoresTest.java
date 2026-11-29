package com.faculdade.sensor;

import static com.faculdade.sensor.SistemaSensores.*;
import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.function.DoubleSupplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class SistemaSensoresTest {

    @BeforeEach
    void limparRegistro() {
        RegistroSensores.getInstance().limpar();      // o Singleton é compartilhado entre testes
    }

    /** Fonte de teste: devolve sempre o mesmo valor. */
    private static DoubleSupplier fixo(double v) {
        return () -> v;
    }

    private static Sensor temperatura(String id, double kelvin) {
        return new SensorTemperatura(id, new LimitesFixos(70, 90), fixo(kelvin));
    }

    // ================================================================ Singleton

    @Nested
    class SingletonTest {
        @Test
        void deveSempreDevolverAMesmaInstancia() {
            assertSame(RegistroSensores.getInstance(), RegistroSensores.getInstance());
        }

        @Test
        void construtorDeveSerPrivado() {
            for (Constructor<?> c : RegistroSensores.class.getDeclaredConstructors()) {
                assertTrue(Modifier.isPrivate(c.getModifiers()));
            }
        }

        @Test
        void registrarEBuscarDevemFuncionar() {
            Sensor s = temperatura("T-01", 300);
            RegistroSensores.getInstance().registrar(s);
            assertSame(s, RegistroSensores.getInstance().buscar("T-01").orElseThrow());
            assertEquals(1, RegistroSensores.getInstance().total());
        }

        @Test
        void estadoDeveSerCompartilhadoPorTodosQueUsamOSingleton() {
            RegistroSensores.getInstance().registrar(temperatura("T-01", 300));
            assertTrue(RegistroSensores.getInstance().buscar("T-01").isPresent());
        }

        @Test
        void idDuplicadoDeveSerRecusadoSemAlterarORegistro() {
            Sensor primeiro = temperatura("T-01", 300);
            RegistroSensores.getInstance().registrar(primeiro);
            assertThrows(IllegalArgumentException.class,
                    () -> RegistroSensores.getInstance().registrar(temperatura("T-01", 310)));
            assertEquals(1, RegistroSensores.getInstance().total());
            assertSame(primeiro, RegistroSensores.getInstance().buscar("T-01").orElseThrow());
        }

        @Test
        void buscaPorIdInexistenteDeveVirVazia() {
            assertTrue(RegistroSensores.getInstance().buscar("X").isEmpty());
        }

        @Test
        void sensorNuloDeveSerRecusado() {
            assertThrows(NullPointerException.class, () -> RegistroSensores.getInstance().registrar(null));
        }

        @Test
        void limparDeveEsvaziarORegistro() {
            RegistroSensores.getInstance().registrar(temperatura("T-01", 300));
            RegistroSensores.getInstance().limpar();
            assertEquals(0, RegistroSensores.getInstance().total());
        }
    }

    // ================================================================ Strategy

    @Nested
    class StrategyTest {
        @Test
        void limitesFixosDevemTerLimitesInclusivos() {
            EstrategiaAlerta e = new LimitesFixos(70, 90);
            assertEquals(Nivel.NORMAL, e.avaliar(69.9));
            assertEquals(Nivel.ALERTA, e.avaliar(70));
            assertEquals(Nivel.ALERTA, e.avaliar(89.9));
            assertEquals(Nivel.CRITICO, e.avaliar(90));
        }

        @Test
        void limitesFixosInvalidosDevemSerRecusados() {
            assertThrows(IllegalArgumentException.class, () -> new LimitesFixos(90, 70));
            assertThrows(IllegalArgumentException.class, () -> new LimitesFixos(70, 70));
            assertThrows(IllegalArgumentException.class, () -> new LimitesFixos(Double.NaN, 70));
        }

        @Test
        void margemDeveOlharADistanciaParaCimaEParaBaixo() {
            EstrategiaAlerta e = new MargemSobreReferencia(500, 50, 100);
            assertEquals(Nivel.NORMAL, e.avaliar(549.9));
            assertEquals(Nivel.NORMAL, e.avaliar(450.1));
            assertEquals(Nivel.ALERTA, e.avaliar(550));
            assertEquals(Nivel.ALERTA, e.avaliar(450));
            assertEquals(Nivel.CRITICO, e.avaliar(600));
            assertEquals(Nivel.CRITICO, e.avaliar(400));
        }

        @Test
        void margemInvalidaDeveSerRecusada() {
            assertThrows(IllegalArgumentException.class, () -> new MargemSobreReferencia(500, 0, 100));
            assertThrows(IllegalArgumentException.class, () -> new MargemSobreReferencia(500, 100, 50));
            assertThrows(IllegalArgumentException.class, () -> new MargemSobreReferencia(500, 50, 50));
            assertThrows(IllegalArgumentException.class, () -> new MargemSobreReferencia(Double.NaN, 50, 100));
        }

        @Test
        void mesmoValorComEstrategiasDiferentesDeveDarNiveisDiferentes() {
            // 80 °C = 353.15 K
            Sensor a = new SensorTemperatura("A", new LimitesFixos(70, 90), fixo(353.15));
            Sensor b = new SensorTemperatura("B", new MargemSobreReferencia(20, 10, 50), fixo(353.15));
            assertEquals(Nivel.ALERTA, a.medir().nivel());
            assertEquals(Nivel.CRITICO, b.medir().nivel());
        }
    }

    // ================================================================ Template Method

    @Nested
    class TemplateMethodTest {
        @Test
        void temperaturaDeveConverterKelvinParaCelsius() {
            assertEquals(27.0, temperatura("T", 300.15).medir().valor(), 1e-9);
        }

        @Test
        void pressaoDeveConverterBarParaKilopascal() {
            Sensor p = new SensorPressao("P", new MargemSobreReferencia(500, 50, 100), fixo(5.5));
            Leitura l = p.medir();
            assertEquals(550.0, l.valor(), 1e-9);
            assertEquals(Nivel.ALERTA, l.nivel());
        }

        @Test
        void leituraDeveTrazerIdValorENivel() {
            Leitura l = temperatura("T-01", 363.15).medir();      // 90 °C
            assertEquals("T-01", l.sensorId());
            assertEquals(90.0, l.valor(), 1e-9);
            assertEquals(Nivel.CRITICO, l.nivel());
        }

        @Test
        void esqueletoDeveSerFinal() throws Exception {
            Method medir = Sensor.class.getDeclaredMethod("medir");
            assertTrue(Modifier.isFinal(medir.getModifiers()));
        }

        @Test
        void conversaoDeveSerChamadaUmaVezPorMedicaoComOBrutoDaFonte() {
            List<Double> recebidos = new ArrayList<>();
            Sensor s = new Sensor("X", new LimitesFixos(1, 2), fixo(7.0)) {
                @Override
                protected double converter(double bruto) {
                    recebidos.add(bruto);
                    return 0.5;
                }
            };
            s.medir();
            s.medir();
            assertEquals(List.of(7.0, 7.0), recebidos);
        }

        @Test
        void leituraNaoFinitaDeveSerRecusadaSemAvisarObservadores() {
            Sensor s = new SensorTemperatura("T", new LimitesFixos(70, 90), fixo(Double.NaN));
            List<Leitura> vistas = new ArrayList<>();
            s.adicionarObservador(vistas::add);
            assertThrows(IllegalStateException.class, s::medir);
            assertTrue(vistas.isEmpty());
        }

        @Test
        void construtorDoSensorDeveValidarOsDados() {
            assertThrows(NullPointerException.class, () -> new SensorTemperatura(null, new LimitesFixos(1, 2), fixo(1)));
            assertThrows(IllegalArgumentException.class, () -> new SensorTemperatura(" ", new LimitesFixos(1, 2), fixo(1)));
            assertThrows(NullPointerException.class, () -> new SensorTemperatura("T", null, fixo(1)));
            assertThrows(NullPointerException.class, () -> new SensorTemperatura("T", new LimitesFixos(1, 2), null));
        }
    }

    // ================================================================ Factory Method

    @Nested
    class FactoryMethodTest {
        @Test
        void fabricaDeTemperaturaDeveCriarSensorDeTemperaturaERegistrar() {
            Sensor s = new FabricaTemperatura(fixo(300.15)).nova("T-01");
            assertInstanceOf(SensorTemperatura.class, s);
            assertEquals(27.0, s.medir().valor(), 1e-9);
            assertSame(s, RegistroSensores.getInstance().buscar("T-01").orElseThrow());
        }

        @Test
        void fabricaDePressaoDeveCriarSensorDePressao() {
            Sensor s = new FabricaPressao(fixo(5.0)).nova("P-01");
            assertInstanceOf(SensorPressao.class, s);
            assertEquals(500.0, s.medir().valor(), 1e-9);
        }

        @Test
        void clienteDeveUsarSoAFabricaAbstrata() {
            FabricaSensor fabrica = new FabricaTemperatura(fixo(300));
            Sensor s = fabrica.nova("T-01");
            assertEquals("T-01", s.id());
        }

        @Test
        void fabricaNovaDeveFuncionarSemMudarOCodigoExistente() {
            FabricaSensor umidade = new FabricaSensor(fixo(40)) {
                @Override
                protected Sensor criar(String id, DoubleSupplier fonte) {
                    return new Sensor(id, new LimitesFixos(60, 80), fonte) {
                        @Override
                        protected double converter(double bruto) {
                            return bruto;
                        }
                    };
                }
            };
            Sensor s = umidade.nova("U-01");
            assertEquals(40.0, s.medir().valor(), 1e-9);
            assertEquals(1, RegistroSensores.getInstance().total());
        }

        @Test
        void idDuplicadoPelaFabricaDeveSerRecusado() {
            FabricaSensor f = new FabricaTemperatura(fixo(300));
            f.nova("T-01");
            assertThrows(IllegalArgumentException.class, () -> f.nova("T-01"));
            assertEquals(1, RegistroSensores.getInstance().total());
        }

        @Test
        void fabricaSemFonteDeveSerRecusada() {
            assertThrows(NullPointerException.class, () -> new FabricaTemperatura(null));
        }

        @Test
        void fabricaDeTemperaturaDeveUsarLimitesDe70E90() {
            assertEquals(Nivel.NORMAL, new FabricaTemperatura(fixo(300.15)).nova("A").medir().nivel());   // 27 °C
            assertEquals(Nivel.ALERTA, new FabricaTemperatura(fixo(353.15)).nova("B").medir().nivel());   // 80 °C
            assertEquals(Nivel.CRITICO, new FabricaTemperatura(fixo(365.15)).nova("C").medir().nivel());  // 92 °C
        }

        @Test
        void fabricaDePressaoDeveUsarReferencia500ComMargens50E100() {
            assertEquals(Nivel.NORMAL, new FabricaPressao(fixo(5.0)).nova("A").medir().nivel());
            assertEquals(Nivel.ALERTA, new FabricaPressao(fixo(5.9)).nova("B").medir().nivel());
            assertEquals(Nivel.CRITICO, new FabricaPressao(fixo(6.0)).nova("C").medir().nivel());
            assertEquals(Nivel.ALERTA, new FabricaPressao(fixo(4.5)).nova("D").medir().nivel());
            assertEquals(Nivel.CRITICO, new FabricaPressao(fixo(4.0)).nova("E").medir().nivel());
        }

        @Test
        void metodoNovaDeveSerFinal() throws Exception {
            assertTrue(Modifier.isFinal(FabricaSensor.class.getDeclaredMethod("nova", String.class).getModifiers()));
        }
    }

    // ================================================================ Observer

    @Nested
    class ObserverTest {
        @Test
        void observadorDeveReceberACadaMedicao() {
            Sensor s = temperatura("T", 300.15);
            List<Leitura> vistas = new ArrayList<>();
            s.adicionarObservador(vistas::add);
            Leitura devolvida = s.medir();
            s.medir();
            assertEquals(2, vistas.size());
            assertEquals(devolvida, vistas.get(0));
        }

        @Test
        void todosOsObservadoresDevemSerAvisados() {
            Sensor s = temperatura("T", 300.15);
            List<String> ordem = new ArrayList<>();
            s.adicionarObservador(l -> ordem.add("a"));
            s.adicionarObservador(l -> ordem.add("b"));
            s.medir();
            assertEquals(List.of("a", "b"), ordem);
        }

        @Test
        void observadorRemovidoNaoDeveMaisReceber() {
            Sensor s = temperatura("T", 300.15);
            List<Leitura> vistas = new ArrayList<>();
            Observador o = vistas::add;
            s.adicionarObservador(o);
            s.medir();
            s.removerObservador(o);
            s.medir();
            assertEquals(1, vistas.size());
        }

        @Test
        void alarmeDeveGuardarSoLeiturasCriticas() {
            double[] kelvin = {300, 355, 370};      // 26,85 / 81,85 / 96,85 °C
            int[] i = {0};
            Sensor s = new SensorTemperatura("T", new LimitesFixos(70, 90), () -> kelvin[i[0]++]);
            Alarme alarme = new Alarme();
            s.adicionarObservador(alarme);
            s.medir();
            s.medir();
            s.medir();
            assertEquals(1, alarme.disparos().size());
            assertEquals(Nivel.CRITICO, alarme.disparos().get(0).nivel());
        }

        @Test
        void listaDeDisparosDeveSerSomenteLeitura() {
            assertThrows(UnsupportedOperationException.class, () -> new Alarme().disparos().add(null));
        }

        @Test
        void observadorNuloDeveSerRecusado() {
            assertThrows(NullPointerException.class, () -> temperatura("T", 300).adicionarObservador(null));
        }

        @Test
        void observadorPodeSeRemoverDuranteOAviso() {
            Sensor s = temperatura("T", 300.15);
            List<String> vistas = new ArrayList<>();
            Observador[] unico = new Observador[1];
            unico[0] = l -> {
                vistas.add("x");
                s.removerObservador(unico[0]);
            };
            s.adicionarObservador(unico[0]);
            s.adicionarObservador(l -> vistas.add("y"));
            s.medir();
            assertEquals(List.of("x", "y"), vistas);
        }
    }

    // ================================================================ Decorator

    @Nested
    class DecoratorTest {
        @Test
        void arredondadoDeveArredondarOValorEManterIdENivel() {
            Sensor s = temperatura("T-01", 300.606);       // 27,456 °C
            Medidor m = new Arredondado(s, 2);
            Leitura l = m.medir();
            assertEquals(27.46, l.valor(), 1e-9);
            assertEquals("T-01", m.id());
            assertEquals(Nivel.NORMAL, l.nivel());
        }

        @Test
        void arredondadoParaZeroCasasDeveDarInteiro() {
            assertEquals(27.0, new Arredondado(temperatura("T", 300.606), 0).medir().valor(), 1e-9);
        }

        @Test
        void casasNegativasDevemSerRecusadas() {
            assertThrows(IllegalArgumentException.class, () -> new Arredondado(temperatura("T", 300), -1));
        }

        @Test
        void historicoDeveGuardarCadaLeitura() {
            ComHistorico m = new ComHistorico(temperatura("T", 300.15));
            Leitura a = m.medir();
            Leitura b = m.medir();
            assertEquals(List.of(a, b), m.historico());
        }

        @Test
        void historicoDeveSerSomenteLeitura() {
            ComHistorico m = new ComHistorico(temperatura("T", 300.15));
            m.medir();
            assertThrows(UnsupportedOperationException.class, () -> m.historico().clear());
        }

        @Test
        void decoradoresPodemSerEmpilhadosEHistoricoGuardaOValorJaDecorado() {
            ComHistorico m = new ComHistorico(new Arredondado(temperatura("T", 300.606), 1));
            m.medir();
            assertEquals(27.5, m.historico().get(0).valor(), 1e-9);
        }

        @Test
        void decoradorNaoDeveAlterarOSensorOriginal() {
            Sensor s = temperatura("T", 300.606);
            new Arredondado(s, 0).medir();
            assertEquals(27.456, s.medir().valor(), 1e-9);
        }

        @Test
        void decoradorDeveAcionarOsObservadoresDoSensor() {
            Sensor s = temperatura("T", 300.15);
            List<Leitura> vistas = new ArrayList<>();
            s.adicionarObservador(vistas::add);
            new Arredondado(s, 0).medir();
            assertEquals(1, vistas.size());
        }

        @Test
        void medidorNuloDeveSerRecusado() {
            assertThrows(NullPointerException.class, () -> new Arredondado(null, 1));
            assertThrows(NullPointerException.class, () -> new ComHistorico(null));
        }
    }

    // ================================================================ Builder

    @Nested
    class BuilderTest {
        @Test
        void semOpcoesDeveDevolverOMedidorBase() {
            Sensor s = temperatura("T", 300);
            assertSame(s, ConstrutorMedidor.de(s).construir());
        }

        @Test
        void deveMontarACadeiaNaOrdemPedida() {
            Medidor m = ConstrutorMedidor.de(temperatura("T", 300.606)).arredondado(1).comHistorico().construir();
            assertInstanceOf(ComHistorico.class, m);
            assertEquals(27.5, m.medir().valor(), 1e-9);
            assertEquals(1, ((ComHistorico) m).historico().size());
        }

        @Test
        void ordemInversaDeveMudarOResultado() {
            Medidor m = ConstrutorMedidor.de(temperatura("T", 300.606)).comHistorico().arredondado(0).construir();
            assertInstanceOf(Arredondado.class, m);
            m.medir();
            // o histórico fica por dentro do arredondamento: guarda o valor sem arredondar
            Medidor interno = ConstrutorMedidor.de(temperatura("T", 300.606)).comHistorico().construir();
            interno.medir();
            assertEquals(27.456, ((ComHistorico) interno).historico().get(0).valor(), 1e-9);
        }

        @Test
        void baseNulaDeveSerRecusada() {
            assertThrows(NullPointerException.class, () -> ConstrutorMedidor.de(null));
        }

        @Test
        void casasInvalidasDevemSerRecusadasNoPasso() {
            ConstrutorMedidor c = ConstrutorMedidor.de(temperatura("T", 300));
            assertThrows(IllegalArgumentException.class, () -> c.arredondado(-2));
        }
    }

    // ================================================================ apoio dos testes novos

    /** Comando falso que registra o que aconteceu e pode ser forçado a falhar. */
    private static final class ComandoEspiao implements Comando {
        final String nome;
        final List<String> log;
        boolean falharAoExecutar;
        boolean falharAoDesfazer;

        ComandoEspiao(String nome, List<String> log) {
            this.nome = nome;
            this.log = log;
        }

        @Override
        public void executar() {
            if (falharAoExecutar) throw new IllegalStateException("falha ao executar " + nome);
            log.add("executar " + nome);
        }

        @Override
        public void desfazer() {
            if (falharAoDesfazer) throw new IllegalStateException("falha ao desfazer " + nome);
            log.add("desfazer " + nome);
        }
    }

    private static SensorLegado legado(String codigo, int centesimos) {
        return new SensorLegado() {
            @Override
            public String codigo() { return codigo; }

            @Override
            public int lerCentesimosDeCelsius() { return centesimos; }
        };
    }

    // ================================================================ State

    @Nested
    class StateTest {
        @Test
        void sensorNovoDeveEstarLigado() {
            assertEquals("LIGADO", temperatura("T", 300).estado().nome());
        }

        @Test
        void sensorDesligadoNaoDeveMedirNemLerAFonteNemAvisarObservadores() {
            int[] leituras = {0};
            Sensor s = new SensorTemperatura("T", new LimitesFixos(70, 90), () -> {
                leituras[0]++;
                return 300;
            });
            List<Leitura> vistas = new ArrayList<>();
            s.adicionarObservador(vistas::add);
            s.desligar();

            IllegalStateException e = assertThrows(IllegalStateException.class, s::medir);

            assertTrue(e.getMessage().contains("desligado"));
            assertEquals(0, leituras[0]);
            assertTrue(vistas.isEmpty());
        }

        @Test
        void ligarDeveVoltarAMedir() {
            Sensor s = temperatura("T", 300.15);
            s.desligar();
            s.ligar();
            assertEquals("LIGADO", s.estado().nome());
            assertEquals(27.0, s.medir().valor(), 1e-9);
        }

        @Test
        void ligarUmSensorLigadoDeveManterLigado() {
            Sensor s = temperatura("T", 300.15);
            s.ligar();
            assertEquals("LIGADO", s.estado().nome());
            assertDoesNotThrow(s::medir);
        }

        @Test
        void desligarDuasVezesDeveManterDesligado() {
            Sensor s = temperatura("T", 300.15);
            s.desligar();
            s.desligar();
            assertEquals("DESLIGADO", s.estado().nome());
            s.ligar();
            assertEquals("LIGADO", s.estado().nome());
        }

        @Test
        void transicoesDosEstadosDevemSerAsEsperadas() {
            Ligado ligado = new Ligado();
            Desligado desligado = new Desligado();
            assertSame(ligado, ligado.ligar());
            assertInstanceOf(Desligado.class, ligado.desligar());
            assertSame(desligado, desligado.desligar());
            assertInstanceOf(Ligado.class, desligado.ligar());
        }

        @Test
        void nomesDosEstadosDevemSerOsEsperados() {
            assertEquals("LIGADO", new Ligado().nome());
            assertEquals("DESLIGADO", new Desligado().nome());
        }
    }

    // ================================================================ Calibração (usada por Command e Memento)

    @Nested
    class CalibracaoTest {
        @Test
        void valoresPadraoDevemSerGanhoUmEOffsetZero() {
            Sensor s = temperatura("T", 300);
            assertEquals(1.0, s.ganho());
            assertEquals(0.0, s.offset());
        }

        @Test
        void calibracaoDeveSerAplicadaDepoisDaConversao() {
            Sensor s = temperatura("T", 300.15);     // 27 °C
            s.calibrar(2.0, 1.0);
            assertEquals(55.0, s.medir().valor(), 1e-9);
        }

        @Test
        void calibracaoInvalidaNaoDeveAlterarONada() {
            Sensor s = temperatura("T", 300);
            s.calibrar(1.5, 2.0);
            assertThrows(IllegalArgumentException.class, () -> s.calibrar(0, 1));
            assertThrows(IllegalArgumentException.class, () -> s.calibrar(-1, 1));
            assertThrows(IllegalArgumentException.class, () -> s.calibrar(Double.NaN, 1));
            assertThrows(IllegalArgumentException.class, () -> s.calibrar(1, Double.POSITIVE_INFINITY));
            assertEquals(1.5, s.ganho());
            assertEquals(2.0, s.offset());
        }

        @Test
        void nivelDeveConsiderarOValorJaCalibrado() {
            Sensor s = temperatura("T", 300.15);     // 27 °C -> normal
            assertEquals(Nivel.NORMAL, s.medir().nivel());
            s.calibrar(3.0, 0.0);                    // 81 °C -> alerta
            assertEquals(Nivel.ALERTA, s.medir().nivel());
        }
    }

    // ================================================================ Memento

    @Nested
    class MementoTest {
        @Test
        void salvarNaoDeveAlterarOSensor() {
            Sensor s = temperatura("T", 300);
            s.calibrar(2.0, 1.0);
            s.desligar();
            s.salvar();
            assertEquals(2.0, s.ganho());
            assertEquals(1.0, s.offset());
            assertEquals("DESLIGADO", s.estado().nome());
        }

        @Test
        void restaurarDeveVoltarGanhoOffsetEEstado() {
            Sensor s = temperatura("T", 300);
            s.calibrar(2.0, 1.0);
            PontoRestauracao ponto = s.salvar();
            s.calibrar(5.0, 9.0);
            s.desligar();

            s.restaurar(ponto);

            assertEquals(2.0, s.ganho());
            assertEquals(1.0, s.offset());
            assertEquals("LIGADO", s.estado().nome());
        }

        @Test
        void restaurarDeveVoltarSensorDesligado() {
            Sensor s = temperatura("T", 300);
            s.desligar();
            PontoRestauracao ponto = s.salvar();
            s.ligar();
            s.restaurar(ponto);
            assertEquals("DESLIGADO", s.estado().nome());
        }

        @Test
        void mesmaFotoDeveServirVariasVezes() {
            Sensor s = temperatura("T", 300);
            PontoRestauracao ponto = s.salvar();
            for (int i = 0; i < 3; i++) {
                s.calibrar(5.0 + i, i);
                s.restaurar(ponto);
                assertEquals(1.0, s.ganho());
                assertEquals(0.0, s.offset());
            }
        }

        @Test
        void fotoNaoDeveSerAfetadaPorMudancasPosteriores() {
            Sensor s = temperatura("T", 300);
            PontoRestauracao ponto = s.salvar();
            s.calibrar(9.0, 9.0);
            s.desligar();
            s.restaurar(ponto);
            assertEquals(1.0, s.ganho());
            assertEquals("LIGADO", s.estado().nome());
        }

        @Test
        void fotoDeOutroSensorDeveSerRecusadaSemAlterarONada() {
            Sensor a = temperatura("A", 300);
            Sensor b = temperatura("B", 300);
            a.calibrar(2.0, 1.0);
            PontoRestauracao deB = b.salvar();
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> a.restaurar(deB));
            assertTrue(e.getMessage().contains("B"));
            assertEquals(2.0, a.ganho());
        }

        @Test
        void pontoNuloOuDesconhecidoDeveSerRecusadoSemAlterarONada() {
            Sensor s = temperatura("T", 300);
            s.calibrar(2.0, 1.0);
            assertThrows(NullPointerException.class, () -> s.restaurar(null));
            assertThrows(IllegalArgumentException.class, () -> s.restaurar(new PontoRestauracao() { }));
            assertEquals(2.0, s.ganho());
        }

        @Test
        void fotoDeveSerPrivadaEImutavel() {
            Class<?> foto = temperatura("T", 300).salvar().getClass();
            assertTrue(Modifier.isPrivate(foto.getModifiers()));
            for (var campo : foto.getDeclaredFields()) {
                assertTrue(Modifier.isFinal(campo.getModifiers()), "campo não final: " + campo.getName());
            }
        }

        @Test
        void interfaceDoPontoNaoDeveExporNada() {
            assertEquals(0, PontoRestauracao.class.getDeclaredMethods().length);
        }
    }

    // ================================================================ Command

    @Nested
    class CommandTest {
        @Test
        void calibrarDeveExecutarEDesfazer() {
            Sensor s = temperatura("T", 300);
            s.calibrar(1.5, 0.5);
            Comando c = new ComandoCalibrar(s, 2.0, 1.0);
            c.executar();
            assertEquals(2.0, s.ganho());
            assertEquals(1.0, s.offset());
            c.desfazer();
            assertEquals(1.5, s.ganho());
            assertEquals(0.5, s.offset());
        }

        @Test
        void desligarELigarDevemExecutarEDesfazer() {
            Sensor s = temperatura("T", 300);
            Comando desligar = new ComandoLigarDesligar(s, false);
            desligar.executar();
            assertEquals("DESLIGADO", s.estado().nome());
            desligar.desfazer();
            assertEquals("LIGADO", s.estado().nome());

            s.desligar();
            Comando ligar = new ComandoLigarDesligar(s, true);
            ligar.executar();
            assertEquals("LIGADO", s.estado().nome());
            ligar.desfazer();
            assertEquals("DESLIGADO", s.estado().nome());
        }

        @Test
        void desfazerDesligarEmSensorJaDesligadoDeveManterDesligado() {
            Sensor s = temperatura("T", 300);
            s.desligar();
            Comando c = new ComandoLigarDesligar(s, false);
            c.executar();
            c.desfazer();
            assertEquals("DESLIGADO", s.estado().nome());
        }

        @Test
        void executarDuasVezesDeveSerRecusado() {
            Comando c = new ComandoCalibrar(temperatura("T", 300), 2.0, 1.0);
            c.executar();
            assertThrows(IllegalStateException.class, c::executar);
        }

        @Test
        void desfazerSemExecutarDeveSerRecusado() {
            Comando c = new ComandoCalibrar(temperatura("T", 300), 2.0, 1.0);
            assertThrows(IllegalStateException.class, c::desfazer);
        }

        @Test
        void desfazerDuasVezesDeveSerRecusado() {
            Comando c = new ComandoCalibrar(temperatura("T", 300), 2.0, 1.0);
            c.executar();
            c.desfazer();
            assertThrows(IllegalStateException.class, c::desfazer);
        }

        @Test
        void comandoPodeSerExecutadoDeNovoDepoisDeDesfeito() {
            Sensor s = temperatura("T", 300);
            Comando c = new ComandoCalibrar(s, 2.0, 1.0);
            c.executar();
            c.desfazer();
            c.executar();
            assertEquals(2.0, s.ganho());
        }

        @Test
        void comandoQueFalhaNaoDeveAlterarONemFicarMarcadoComoExecutado() {
            Sensor s = temperatura("T", 300);
            Comando c = new ComandoCalibrar(s, 0.0, 1.0);          // ganho inválido
            assertThrows(IllegalArgumentException.class, c::executar);
            assertEquals(1.0, s.ganho());
            assertThrows(IllegalStateException.class, c::desfazer);  // não ficou "executado"
        }

        @Test
        void falhaNoMeioDaAplicacaoDeveRestaurarOSensor() {
            Sensor s = temperatura("T", 300);
            Comando c = new ComandoComMemento(s) {
                @Override
                protected void aplicar() {
                    sensor.calibrar(5.0, 5.0);
                    sensor.desligar();
                    throw new IllegalStateException("boom");
                }
            };
            IllegalStateException e = assertThrows(IllegalStateException.class, c::executar);
            assertEquals("boom", e.getMessage());
            assertEquals(1.0, s.ganho());
            assertEquals(0.0, s.offset());
            assertEquals("LIGADO", s.estado().nome());
        }

        @Test
        void sensorNuloDeveSerRecusado() {
            assertThrows(NullPointerException.class, () -> new ComandoCalibrar(null, 1, 0));
            assertThrows(NullPointerException.class, () -> new ComandoLigarDesligar(null, true));
        }

        @Test
        void executarEDesfazerDevemSerFinais() throws Exception {
            assertTrue(Modifier.isFinal(ComandoComMemento.class.getDeclaredMethod("executar").getModifiers()));
            assertTrue(Modifier.isFinal(ComandoComMemento.class.getDeclaredMethod("desfazer").getModifiers()));
        }

        // ---- invoker

        @Test
        void painelDeveDesfazerNaOrdemInversa() {
            List<String> log = new ArrayList<>();
            PainelOperacao painel = new PainelOperacao();
            painel.executar(new ComandoEspiao("a", log));
            painel.executar(new ComandoEspiao("b", log));
            assertTrue(painel.desfazer());
            assertTrue(painel.desfazer());
            assertEquals(List.of("executar a", "executar b", "desfazer b", "desfazer a"), log);
        }

        @Test
        void painelSemComandosDeveDevolverFalso() {
            assertFalse(new PainelOperacao().desfazer());
        }

        @Test
        void painelDeveContarOsComandosExecutados() {
            PainelOperacao painel = new PainelOperacao();
            painel.executar(new ComandoEspiao("a", new ArrayList<>()));
            painel.executar(new ComandoEspiao("b", new ArrayList<>()));
            assertEquals(2, painel.tamanho());
            painel.desfazer();
            assertEquals(1, painel.tamanho());
        }

        @Test
        void comandoQueFalhaNaoDeveEntrarNaPilha() {
            PainelOperacao painel = new PainelOperacao();
            ComandoEspiao ruim = new ComandoEspiao("ruim", new ArrayList<>());
            ruim.falharAoExecutar = true;
            assertThrows(IllegalStateException.class, () -> painel.executar(ruim));
            assertEquals(0, painel.tamanho());
        }

        @Test
        void desfazerQueFalhaNaoDevePerderOComando() {
            List<String> log = new ArrayList<>();
            PainelOperacao painel = new PainelOperacao();
            ComandoEspiao c = new ComandoEspiao("a", log);
            painel.executar(c);
            c.falharAoDesfazer = true;
            assertThrows(IllegalStateException.class, painel::desfazer);
            assertEquals(1, painel.tamanho());
            c.falharAoDesfazer = false;
            assertTrue(painel.desfazer());
        }

        @Test
        void comandoNuloDeveSerRecusado() {
            assertThrows(NullPointerException.class, () -> new PainelOperacao().executar(null));
        }

        @Test
        void painelDeveDesfazerVariasCalibracoesAteOEstadoOriginal() {
            Sensor s = temperatura("T", 300);
            PainelOperacao painel = new PainelOperacao();
            painel.executar(new ComandoCalibrar(s, 2.0, 1.0));
            painel.executar(new ComandoCalibrar(s, 3.0, 2.0));
            painel.executar(new ComandoLigarDesligar(s, false));
            painel.desfazer();
            assertEquals("LIGADO", s.estado().nome());
            painel.desfazer();
            assertEquals(2.0, s.ganho());
            painel.desfazer();
            assertEquals(1.0, s.ganho());
            assertEquals(0.0, s.offset());
        }
    }

    // ================================================================ Chain of Responsibility

    @Nested
    class ChainTest {
        private final Leitura normal = new Leitura("T", 20, Nivel.NORMAL);
        private final Leitura alerta = new Leitura("T", 80, Nivel.ALERTA);
        private final Leitura critica = new Leitura("T", 95, Nivel.CRITICO);

        private EquipeEmergencia emergencia;
        private OperadorPlantao plantao;
        private ArquivoGeral arquivo;

        @BeforeEach
        void montarCadeia() {
            emergencia = new EquipeEmergencia();
            plantao = new OperadorPlantao();
            arquivo = new ArquivoGeral();
            emergencia.encadear(plantao).encadear(arquivo);
        }

        @Test
        void leituraCriticaDeveIrParaAEmergencia() {
            emergencia.tratar(critica);
            assertEquals(List.of(critica), emergencia.tratadas());
            assertTrue(plantao.tratadas().isEmpty());
            assertTrue(arquivo.tratadas().isEmpty());
        }

        @Test
        void leituraDeAlertaDeveIrParaOPlantao() {
            emergencia.tratar(alerta);
            assertTrue(emergencia.tratadas().isEmpty());
            assertEquals(List.of(alerta), plantao.tratadas());
            assertTrue(arquivo.tratadas().isEmpty());
        }

        @Test
        void leituraNormalDeveIrParaOArquivo() {
            emergencia.tratar(normal);
            assertTrue(emergencia.tratadas().isEmpty());
            assertTrue(plantao.tratadas().isEmpty());
            assertEquals(List.of(normal), arquivo.tratadas());
        }

        @Test
        void soUmElodeveTratarCadaLeitura() {
            emergencia.tratar(critica);
            emergencia.tratar(alerta);
            emergencia.tratar(normal);
            assertEquals(1, emergencia.tratadas().size());
            assertEquals(1, plantao.tratadas().size());
            assertEquals(1, arquivo.tratadas().size());
        }

        @Test
        void elosSemProximoNaoDevemFalharQuandoNinguemAceita() {
            EquipeEmergencia sozinha = new EquipeEmergencia();
            assertDoesNotThrow(() -> sozinha.tratar(normal));
            assertTrue(sozinha.tratadas().isEmpty());
        }

        @Test
        void aOrdemDaCadeiaDeveImportar() {
            ArquivoGeral primeiro = new ArquivoGeral();
            EquipeEmergencia depois = new EquipeEmergencia();
            primeiro.encadear(depois);
            primeiro.tratar(critica);
            assertEquals(1, primeiro.tratadas().size());
            assertTrue(depois.tratadas().isEmpty());
        }

        @Test
        void encadearDeveDevolverOProximoElo() {
            EquipeEmergencia a = new EquipeEmergencia();
            OperadorPlantao b = new OperadorPlantao();
            assertSame(b, a.encadear(b));
        }

        @Test
        void encadearNuloDeveSerRecusado() {
            assertThrows(NullPointerException.class, () -> new EquipeEmergencia().encadear(null));
        }

        @Test
        void listaDeTratadasDeveSerSomenteLeitura() {
            assertThrows(UnsupportedOperationException.class, () -> emergencia.tratadas().add(critica));
        }

        @Test
        void encaminhadorDeveEntregarAsLeiturasDoSensorACadeia() {
            Sensor s = temperatura("T", 370.0);        // 96,85 °C -> crítico
            s.adicionarObservador(new EncaminhadorAlertas(emergencia));
            s.medir();
            assertEquals(1, emergencia.tratadas().size());
            assertEquals(Nivel.CRITICO, emergencia.tratadas().get(0).nivel());
        }

        @Test
        void encaminhadorSemCadeiaDeveSerRecusado() {
            assertThrows(NullPointerException.class, () -> new EncaminhadorAlertas(null));
        }
    }

    // ================================================================ Composite

    @Nested
    class CompositeTest {
        @Test
        void folhaDeveColetarUmaLeitura() {
            List<Leitura> l = new FolhaSensor(temperatura("T-01", 300.15)).coletar();
            assertEquals(1, l.size());
            assertEquals("T-01", l.get(0).sensorId());
        }

        @Test
        void grupoDeveColetarTudoNaOrdem() {
            GrupoSensores g = new GrupoSensores("área");
            g.adicionar(new FolhaSensor(temperatura("A", 300)));
            g.adicionar(new FolhaSensor(temperatura("B", 300)));
            assertEquals(List.of("A", "B"), g.coletar().stream().map(Leitura::sensorId).toList());
        }

        @Test
        void gruposAninhadosDevemSerColetadosPorInteiro() {
            GrupoSensores raiz = new GrupoSensores("planta");
            GrupoSensores sub = new GrupoSensores("sub");
            raiz.adicionar(new FolhaSensor(temperatura("A", 300)));
            sub.adicionar(new FolhaSensor(temperatura("B", 300)));
            sub.adicionar(new FolhaSensor(temperatura("C", 300)));
            raiz.adicionar(sub);
            raiz.adicionar(new FolhaSensor(temperatura("D", 300)));
            assertEquals(List.of("A", "B", "C", "D"), raiz.coletar().stream().map(Leitura::sensorId).toList());
        }

        @Test
        void grupoVazioDeveColetarListaVazia() {
            assertTrue(new GrupoSensores("vazio").coletar().isEmpty());
        }

        @Test
        void falhaDeUmSensorDevePropagar() {
            Sensor ruim = temperatura("B", 300);
            ruim.desligar();
            GrupoSensores g = new GrupoSensores("área");
            g.adicionar(new FolhaSensor(temperatura("A", 300)));
            g.adicionar(new FolhaSensor(ruim));
            assertThrows(IllegalStateException.class, g::coletar);
        }

        @Test
        void componenteInvalidoDeveSerRecusado() {
            GrupoSensores g = new GrupoSensores("área");
            assertThrows(NullPointerException.class, () -> g.adicionar(null));
            assertThrows(IllegalArgumentException.class, () -> g.adicionar(g));
            assertTrue(g.coletar().isEmpty());
        }

        @Test
        void nomeEMedidorInvalidosDevemSerRecusados() {
            assertThrows(NullPointerException.class, () -> new GrupoSensores(null));
            assertThrows(IllegalArgumentException.class, () -> new GrupoSensores(" "));
            assertThrows(NullPointerException.class, () -> new FolhaSensor(null));
            assertEquals("área", new GrupoSensores("área").nome());
        }
    }

    // ================================================================ Iterator

    @Nested
    class IteratorTest {
        private List<String> ids(Iterable<Medidor> it) {
            List<String> r = new ArrayList<>();
            for (Medidor m : it) r.add(m.id());
            return r;
        }

        @Test
        void deveCaminharPelosMedidoresDeGruposAninhadosNaOrdem() {
            GrupoSensores raiz = new GrupoSensores("planta");
            GrupoSensores sub = new GrupoSensores("sub");
            raiz.adicionar(new FolhaSensor(temperatura("A", 300)));
            sub.adicionar(new FolhaSensor(temperatura("B", 300)));
            sub.adicionar(new FolhaSensor(temperatura("B2", 300)));
            raiz.adicionar(sub);
            raiz.adicionar(new FolhaSensor(temperatura("C", 300)));
            assertEquals(List.of("A", "B", "B2", "C"), ids(raiz));
        }

        @Test
        void folhaDeveTerUmUnicoMedidor() {
            assertEquals(List.of("A"), ids(new FolhaSensor(temperatura("A", 300))));
        }

        @Test
        void grupoVazioNaoDeveTerNada() {
            assertFalse(new GrupoSensores("vazio").iterator().hasNext());
        }

        @Test
        void passarDoFimDeveLancarExcecao() {
            GrupoSensores g = new GrupoSensores("g");
            g.adicionar(new FolhaSensor(temperatura("A", 300)));
            Iterator<Medidor> it = g.iterator();
            it.next();
            assertFalse(it.hasNext());
            assertThrows(NoSuchElementException.class, it::next);
        }

        @Test
        void hasNextNaoDeveAvancarOIterador() {
            GrupoSensores g = new GrupoSensores("g");
            g.adicionar(new FolhaSensor(temperatura("A", 300)));
            Iterator<Medidor> it = g.iterator();
            assertTrue(it.hasNext());
            assertTrue(it.hasNext());
            assertEquals("A", it.next().id());
        }

        @Test
        void iteradorDeveSerUmaFotoDoMomento() {
            GrupoSensores g = new GrupoSensores("g");
            g.adicionar(new FolhaSensor(temperatura("A", 300)));
            Iterator<Medidor> it = g.iterator();
            g.adicionar(new FolhaSensor(temperatura("B", 300)));
            it.next();
            assertFalse(it.hasNext());
            assertEquals(List.of("A", "B"), ids(g));
        }

        @Test
        void removerPeloIteradorNaoDeveSerPermitido() {
            GrupoSensores g = new GrupoSensores("g");
            g.adicionar(new FolhaSensor(temperatura("A", 300)));
            Iterator<Medidor> it = g.iterator();
            it.next();
            assertThrows(UnsupportedOperationException.class, it::remove);
        }
    }

    // ================================================================ Adapter

    @Nested
    class AdapterTest {
        @Test
        void deveConverterCentesimosParaCelsius() {
            Medidor m = new AdaptadorLegado(legado("LEG-1", 4550), new LimitesFixos(70, 90));
            assertEquals(45.5, m.medir().valor(), 1e-9);
        }

        @Test
        void deveConverterValoresNegativos() {
            Medidor m = new AdaptadorLegado(legado("LEG-1", -1250), new LimitesFixos(70, 90));
            assertEquals(-12.5, m.medir().valor(), 1e-9);
        }

        @Test
        void idDeveSerOCodigoDoLegado() {
            Medidor m = new AdaptadorLegado(legado("LEG-1", 0), new LimitesFixos(70, 90));
            assertEquals("LEG-1", m.id());
            assertEquals("LEG-1", m.medir().sensorId());
        }

        @Test
        void nivelDeveVirDaEstrategia() {
            assertEquals(Nivel.CRITICO, new AdaptadorLegado(legado("L", 9500), new LimitesFixos(70, 90)).medir().nivel());
            assertEquals(Nivel.ALERTA, new AdaptadorLegado(legado("L", 7500), new LimitesFixos(70, 90)).medir().nivel());
            assertEquals(Nivel.NORMAL, new AdaptadorLegado(legado("L", 2000), new LimitesFixos(70, 90)).medir().nivel());
        }

        @Test
        void falhaDoLegadoDeveVirarExcecaoClara() {
            Medidor m = new AdaptadorLegado(legado("LEG-1", Integer.MIN_VALUE), new LimitesFixos(70, 90));
            IllegalStateException e = assertThrows(IllegalStateException.class, m::medir);
            assertTrue(e.getMessage().contains("LEG-1"));
        }

        @Test
        void deveLerOLegadoACadaMedicao() {
            int[] chamadas = {0};
            SensorLegado l = new SensorLegado() {
                public String codigo() { return "L"; }
                public int lerCentesimosDeCelsius() { return 1000 * ++chamadas[0]; }
            };
            Medidor m = new AdaptadorLegado(l, new LimitesFixos(70, 90));
            assertEquals(10.0, m.medir().valor(), 1e-9);
            assertEquals(20.0, m.medir().valor(), 1e-9);
        }

        @Test
        void adaptadorDeveFuncionarComDecoradores() {
            Medidor m = ConstrutorMedidor.de(new AdaptadorLegado(legado("L", 4550), new LimitesFixos(70, 90)))
                    .arredondado(0).construir();
            assertEquals(46.0, m.medir().valor(), 1e-9);
        }

        @Test
        void argumentosNulosDevemSerRecusados() {
            assertThrows(NullPointerException.class, () -> new AdaptadorLegado(null, new LimitesFixos(1, 2)));
            assertThrows(NullPointerException.class, () -> new AdaptadorLegado(legado("L", 0), null));
        }
    }

    // ================================================================ Proxy

    @Nested
    class ProxyTest {
        @Test
        void naoDeveCriarOMedidorAteAPrimeiraMedicao() {
            int[] criacoes = {0};
            ProxyPreguicoso p = new ProxyPreguicoso("T", () -> {
                criacoes[0]++;
                return temperatura("T", 300.15);
            });
            assertEquals("T", p.id());
            assertEquals(0, criacoes[0]);
            p.medir();
            assertEquals(1, criacoes[0]);
        }

        @Test
        void deveCriarOMedidorUmaUnicaVez() {
            int[] criacoes = {0};
            ProxyPreguicoso p = new ProxyPreguicoso("T", () -> {
                criacoes[0]++;
                return temperatura("T", 300.15);
            });
            p.medir();
            p.medir();
            p.medir();
            assertEquals(1, criacoes[0]);
        }

        @Test
        void deveDelegarAMedicaoAoMedidorReal() {
            ProxyPreguicoso p = new ProxyPreguicoso("T", () -> temperatura("T", 300.15));
            assertEquals(27.0, p.medir().valor(), 1e-9);
        }

        @Test
        void falhaNaCriacaoNaoDeveSerGuardada() {
            int[] chamadas = {0};
            ProxyPreguicoso p = new ProxyPreguicoso("T", () -> {
                if (++chamadas[0] == 1) throw new IllegalStateException("sem conexão");
                return temperatura("T", 300.15);
            });
            assertThrows(IllegalStateException.class, p::medir);
            assertEquals(27.0, p.medir().valor(), 1e-9);
            assertEquals(2, chamadas[0]);
        }

        @Test
        void criadorQueDevolveNuloDeveSerRecusadoENaoGuardado() {
            int[] chamadas = {0};
            ProxyPreguicoso p = new ProxyPreguicoso("T", () -> ++chamadas[0] == 1 ? null : temperatura("T", 300.15));
            NullPointerException e = assertThrows(NullPointerException.class, p::medir);
            assertTrue(e.getMessage().contains("medidor nulo"));
            assertDoesNotThrow(p::medir);
            assertEquals(2, chamadas[0]);
        }

        @Test
        void argumentosInvalidosDevemSerRecusados() {
            assertThrows(NullPointerException.class, () -> new ProxyPreguicoso(null, () -> null));
            assertThrows(IllegalArgumentException.class, () -> new ProxyPreguicoso(" ", () -> null));
            assertThrows(NullPointerException.class, () -> new ProxyPreguicoso("T", null));
        }
    }

    // ================================================================ Facade

    @Nested
    class FacadeTest {
        private CentralMonitoramento central;

        @BeforeEach
        void criarCentral() {
            central = new CentralMonitoramento();
        }

        @Test
        void deveAdicionarTemperaturaEMedirComUmaCasaDecimal() {
            central.adicionarTemperatura("T-01", fixo(300.606));      // 27,456 °C
            assertEquals(27.5, central.medir("T-01").valor(), 1e-9);
        }

        @Test
        void deveAdicionarPressaoEMedir() {
            central.adicionarPressao("P-01", fixo(5.5));
            Leitura l = central.medir("P-01");
            assertEquals(550.0, l.valor(), 1e-9);
            assertEquals(Nivel.ALERTA, l.nivel());
        }

        @Test
        void medirTudoDeveMedirTodosNaOrdemDeCadastro() {
            central.adicionarTemperatura("T-01", fixo(300.15));
            central.adicionarPressao("P-01", fixo(5.0));
            central.adicionarLegado(legado("LEG-1", 4000), new LimitesFixos(70, 90));
            assertEquals(List.of("T-01", "P-01", "LEG-1"),
                    central.medirTudo().stream().map(Leitura::sensorId).toList());
        }

        @Test
        void idDuplicadoDeveSerRecusadoSemAlterarACentral() {
            central.adicionarTemperatura("T-01", fixo(300.15));
            assertThrows(IllegalArgumentException.class, () -> central.adicionarPressao("T-01", fixo(5.0)));
            assertEquals(1, central.medirTudo().size());
            assertEquals(1, RegistroSensores.getInstance().total());
        }

        @Test
        void legadoDuplicadoDeveSerRecusado() {
            central.adicionarLegado(legado("LEG-1", 4000), new LimitesFixos(70, 90));
            assertThrows(IllegalArgumentException.class,
                    () -> central.adicionarLegado(legado("LEG-1", 5000), new LimitesFixos(70, 90)));
            assertEquals(1, central.medirTudo().size());
        }

        @Test
        void sensorDesconhecidoDeveSerRecusado() {
            assertThrows(IllegalArgumentException.class, () -> central.medir("X"));
            assertThrows(IllegalArgumentException.class, () -> central.calibrar("X", 2, 1));
            assertThrows(IllegalArgumentException.class, () -> central.desligar("X"));
        }

        @Test
        void calibrarEDesfazerPelaFachada() {
            central.adicionarTemperatura("T-01", fixo(300.15));      // 27 °C
            central.calibrar("T-01", 2.0, 1.0);
            assertEquals(55.0, central.medir("T-01").valor(), 1e-9);
            assertTrue(central.desfazer());
            assertEquals(27.0, central.medir("T-01").valor(), 1e-9);
        }

        @Test
        void calibracaoInvalidaNaoDeveEntrarNoHistoricoDeDesfazer() {
            central.adicionarTemperatura("T-01", fixo(300.15));
            assertThrows(IllegalArgumentException.class, () -> central.calibrar("T-01", 0, 1));
            assertFalse(central.desfazer());
        }

        @Test
        void sensorLegadoNaoDeveAceitarComandos() {
            central.adicionarLegado(legado("LEG-1", 4000), new LimitesFixos(70, 90));
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                    () -> central.calibrar("LEG-1", 2, 1));
            assertTrue(e.getMessage().contains("LEG-1"));
            assertFalse(central.desfazer());
        }

        @Test
        void desligarELigarDevemAfetarAMedicao() {
            central.adicionarTemperatura("T-01", fixo(300.15));
            central.desligar("T-01");
            assertThrows(IllegalStateException.class, () -> central.medir("T-01"));
            central.ligar("T-01");
            assertDoesNotThrow(() -> central.medir("T-01"));
        }

        @Test
        void desfazerUmDesligarDeveVoltarAMedir() {
            central.adicionarTemperatura("T-01", fixo(300.15));
            central.desligar("T-01");
            central.desfazer();
            assertDoesNotThrow(() -> central.medir("T-01"));
        }

        @Test
        void desfazerSemNadaDeveDevolverFalso() {
            assertFalse(central.desfazer());
        }

        @Test
        void emergenciasEAlertasDevemSerEncaminhados() {
            central.adicionarTemperatura("T-01", fixo(370.0));       // 96,85 °C -> crítico
            central.adicionarTemperatura("T-02", fixo(353.15));      // 80 °C -> alerta
            central.adicionarTemperatura("T-03", fixo(300.15));      // 27 °C -> normal
            central.medirTudo();
            assertEquals(1, central.emergencias().size());
            assertEquals("T-01", central.emergencias().get(0).sensorId());
            assertEquals(1, central.alertas().size());
            assertEquals("T-02", central.alertas().get(0).sensorId());
            assertEquals(1, central.arquivadas().size());
            assertEquals("T-03", central.arquivadas().get(0).sensorId());
        }

        @Test
        void sensorLegadoNaoPassaPelosAlertasPorqueNaoTemObservadores() {
            central.adicionarLegado(legado("LEG-1", 9500), new LimitesFixos(70, 90));
            assertEquals(Nivel.CRITICO, central.medir("LEG-1").nivel());
            assertTrue(central.emergencias().isEmpty());
        }

        @Test
        void sensoresDaFachadaDevemEstarNoRegistroUnico() {
            central.adicionarTemperatura("T-01", fixo(300.15));
            assertTrue(RegistroSensores.getInstance().buscar("T-01").isPresent());
        }
    }

    // ================================================================ todos juntos

    @Test
    void padroesDevemFuncionarJuntos() {
        double[] kelvin = {300.606, 370.0};
        int[] i = {0};
        // Factory Method + Singleton
        new FabricaTemperatura(() -> kelvin[i[0]++]).nova("T-01");
        Sensor sensor = RegistroSensores.getInstance().buscar("T-01").orElseThrow();
        // Observer
        Alarme alarme = new Alarme();
        sensor.adicionarObservador(alarme);
        // Builder + Decorator
        Medidor medidor = ConstrutorMedidor.de(sensor).arredondado(1).comHistorico().construir();
        // Template Method + Strategy
        Leitura normal = medidor.medir();
        Leitura critica = medidor.medir();

        assertEquals(27.5, normal.valor(), 1e-9);
        assertEquals(Nivel.NORMAL, normal.nivel());
        assertEquals(96.9, critica.valor(), 1e-9);
        assertEquals(Nivel.CRITICO, critica.nivel());
        assertEquals(1, alarme.disparos().size());
        assertEquals(2, ((ComHistorico) medidor).historico().size());
    }
}