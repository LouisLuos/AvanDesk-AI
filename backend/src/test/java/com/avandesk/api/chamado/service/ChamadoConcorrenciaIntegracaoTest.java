package com.avandesk.api.chamado.service;

import com.avandesk.api.catalogo.entity.Categoria;
import com.avandesk.api.catalogo.repository.CategoriaRepository;
import com.avandesk.api.chamado.entity.CanalOrigem;
import com.avandesk.api.chamado.entity.Chamado;
import com.avandesk.api.chamado.entity.EventoHistorico;
import com.avandesk.api.chamado.entity.OrigemDado;
import com.avandesk.api.chamado.entity.Solicitante;
import com.avandesk.api.chamado.entity.StatusChamado;
import com.avandesk.api.chamado.entity.TipoEvento;
import com.avandesk.api.chamado.repository.ChamadoRepository;
import com.avandesk.api.chamado.repository.EventoHistoricoRepository;
import com.avandesk.api.chamado.repository.SolicitanteRepository;
import com.avandesk.api.core.exception.ConflitoException;
import com.avandesk.api.core.exception.OperacaoNaoPermitidaException;
import com.avandesk.api.unidade.entity.Unidade;
import com.avandesk.api.unidade.repository.UnidadeRepository;
import com.avandesk.api.usuario.entity.PerfilUsuario;
import com.avandesk.api.usuario.entity.Usuario;
import com.avandesk.api.usuario.repository.UsuarioRepository;
import jakarta.persistence.OptimisticLockException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Testes de concorrência otimista (@Version) e governança na reatribuição (HU19 / T19.4).
 */
@SpringBootTest
class ChamadoConcorrenciaIntegracaoTest {

    @Autowired private ChamadoService chamadoService;
    @Autowired private ChamadoRepository chamadoRepository;
    @Autowired private EventoHistoricoRepository eventoHistoricoRepository;
    @Autowired private SolicitanteRepository solicitanteRepository;
    @Autowired private UnidadeRepository unidadeRepository;
    @Autowired private CategoriaRepository categoriaRepository;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private PlatformTransactionManager transactionManager;

    @Test
    void devePermitirApenasUmaThreadAssumirOChamadoCom5ThreadsSimultaneasEExigirJustificativaNaReatribuicao() throws Exception {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);

        List<Usuario> analistas = new ArrayList<>();
        UUID chamadoId = tx.execute(status -> {
            Unidade unidade = unidadeRepository.findByAtivoOrderByNomeAsc(true).getFirst();
            Categoria categoria = categoriaRepository.findByAtivoTrueOrderByNomeAsc().getFirst();

            for (int i = 0; i < 5; i++) {
                Usuario u = new Usuario();
                u.setNome("Analista Concorrencia " + i);
                u.setEmail("concorrencia." + UUID.randomUUID() + "@lumen.local");
                u.setSenhaHash("$2a$10$wP24GU5mL0ysN//Ga3xCOusMZmd/oxAXXqlRX4XQtK7LUhWPLYAa.");
                u.setPerfil(PerfilUsuario.ANALISTA_SUPORTE);
                u.setAtivo(true);
                analistas.add(usuarioRepository.save(u));
            }

            Solicitante sol = new Solicitante();
            sol.setNome("Solicitante Concorrencia");
            sol.setTelefone("+5581999990001");
            sol.setEmail("sol.conc." + UUID.randomUUID() + "@lumen.local");
            sol = solicitanteRepository.save(sol);

            Chamado c = new Chamado();
            c.setCodigo("LUM-2099-" + (100000 + (int) (Math.random() * 899999)));
            c.setUnidade(unidade);
            c.setSolicitante(sol);
            c.setCanalOrigem(CanalOrigem.LIGACAO);
            c.setDescricao("Chamado de teste de concorrência otimista (HU19).");
            c.setCategoria(categoria);
            c.setStatus(StatusChamado.ABERTO);
            c.setCriadoPor(analistas.getFirst());
            c.setAbertoEm(Instant.now());
            c.setOrigemDado(OrigemDado.TESTE);
            return chamadoRepository.save(c).getId();
        });

        assertNotNull(chamadoId);

        int numThreads = 5;
        ExecutorService pool = Executors.newFixedThreadPool(numThreads);
        CountDownLatch prontas = new CountDownLatch(numThreads);
        CountDownLatch largada = new CountDownLatch(1);
        AtomicInteger sucessos = new AtomicInteger();
        AtomicInteger conflitos = new AtomicInteger();
        List<Future<?>> futures = new ArrayList<>();

        for (int i = 0; i < numThreads; i++) {
            Usuario analista = analistas.get(i);
            futures.add(pool.submit(() -> {
                SecurityContextHolder.getContext().setAuthentication(
                    new UsernamePasswordAuthenticationToken(
                        analista.getEmail(), null, List.of(new SimpleGrantedAuthority("ROLE_ANALISTA_SUPORTE"))));
                try {
                    prontas.countDown();
                    largada.await();
                    chamadoService.atribuirResponsavel(chamadoId, analista.getId(), null, 0L);
                    sucessos.incrementAndGet();
                } catch (ObjectOptimisticLockingFailureException | OptimisticLockException | ConflitoException ex) {
                    conflitos.incrementAndGet();
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                } finally {
                    SecurityContextHolder.clearContext();
                }
            }));
        }

        prontas.await();
        largada.countDown();
        for (Future<?> f : futures) {
            f.get();
        }
        pool.shutdown();

        assertEquals(1, sucessos.get(), "Exatamente 1 thread deve assumir o chamado com sucesso");
        assertEquals(4, conflitos.get(), "As outras 4 threads devem receber conflito (409)");

        // Valida obrigatoriedade de justificativa (>= 15 caracteres) na reatribuição
        Chamado atualizado = chamadoRepository.findDetalheById(chamadoId).orElseThrow();
        Usuario donoAtual = atualizado.getResponsavel();
        assertNotNull(donoAtual);
        Usuario novoAnalista = analistas.stream()
            .filter(a -> !a.getId().equals(donoAtual.getId()))
            .findFirst()
            .orElseThrow();

        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(
                novoAnalista.getEmail(), null, List.of(new SimpleGrantedAuthority("ROLE_ANALISTA_SUPORTE"))));
        try {
            assertThrows(OperacaoNaoPermitidaException.class, () ->
                chamadoService.atribuirResponsavel(chamadoId, novoAnalista.getId(), "Curta", atualizado.getVersao()));

            String justificativaValida = "Troca de turno operacional, assumindo atendimento imediato.";
            var detalheReatribuido = chamadoService.atribuirResponsavel(
                chamadoId, novoAnalista.getId(), justificativaValida, atualizado.getVersao());

            assertEquals(novoAnalista.getId(), detalheReatribuido.responsavel().id());

            List<EventoHistorico> eventos = eventoHistoricoRepository.findByChamadoIdOrderByOcorridoEmAsc(chamadoId);
            EventoHistorico evReatribuido = eventos.stream()
                .filter(e -> e.getTipo() == TipoEvento.CHAMADO_REATRIBUIDO)
                .findFirst()
                .orElseThrow();
            assertEquals(donoAtual.getNome(), evReatribuido.getDados().get("responsavel_anterior_nome"));
            assertEquals(novoAnalista.getNome(), evReatribuido.getDados().get("responsavel_nome"));
            assertEquals(justificativaValida, evReatribuido.getDados().get("justificativa"));
            assertTrue(detalheReatribuido.versao() > atualizado.getVersao());
        } finally {
            SecurityContextHolder.clearContext();
        }
    }
}
