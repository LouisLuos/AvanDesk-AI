package com.avandesk.api.dashboard.service;

import com.avandesk.api.catalogo.entity.Categoria;
import com.avandesk.api.catalogo.repository.CategoriaRepository;
import com.avandesk.api.chamado.entity.CanalOrigem;
import com.avandesk.api.chamado.entity.Chamado;
import com.avandesk.api.chamado.entity.OrigemDado;
import com.avandesk.api.chamado.entity.Prioridade;
import com.avandesk.api.chamado.entity.Solicitante;
import com.avandesk.api.chamado.entity.StatusChamado;
import com.avandesk.api.chamado.repository.ChamadoRepository;
import com.avandesk.api.chamado.repository.SolicitanteRepository;
import com.avandesk.api.dashboard.dto.AgrupamentoVolumeBarras;
import com.avandesk.api.dashboard.dto.DashboardResumoResponse;
import com.avandesk.api.dashboard.dto.DistribuicaoPrioridadesResponse;
import com.avandesk.api.dashboard.dto.VolumeBarrasResponse;
import com.avandesk.api.unidade.entity.Unidade;
import com.avandesk.api.unidade.repository.UnidadeRepository;
import com.avandesk.api.usuario.entity.PerfilUsuario;
import com.avandesk.api.usuario.entity.Usuario;
import com.avandesk.api.usuario.repository.UsuarioRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * QA (T23.4): Oráculo matemático e segregação de escopo da HU23 no PostgreSQL real.
 * Roda em transação revertida no fim (setRollbackOnly).
 */
@SpringBootTest
@TestPropertySource(properties = "nexo.origem-dado=REAL")
class DashboardPainelIntegracaoTest {

    @Autowired
    private DashboardPainelService painelService;

    @Autowired
    private ChamadoRepository chamadoRepository;

    @Autowired
    private UnidadeRepository unidadeRepository;

    @Autowired
    private CategoriaRepository categoriaRepository;

    @Autowired
    private SolicitanteRepository solicitanteRepository;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Test
    void deveValidarOraculoMatematicoEEscopoDeGestorUnidade() {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        tx.executeWithoutResult(status -> {
            status.setRollbackOnly();
            try {
                Instant agora = Instant.now().truncatedTo(ChronoUnit.SECONDS);
                Instant inicio = agora.minus(7, ChronoUnit.DAYS);
                Instant fim = agora.plus(1, ChronoUnit.MINUTES);

                Unidade unidadeA = criarUnidade("U.81 Oráculo A", "ORAC-A");
                Unidade unidadeB = criarUnidade("U.82 Oráculo B", "ORAC-B");
                Categoria categoria = categoriaRepository.findAll().stream().findFirst().orElseThrow();
                Solicitante solicitante = criarSolicitante();

                Usuario lideranca = usuarioRepository.findByEmail("lideranca@lumen.local").orElseThrow();
                Usuario gestorA = criarGestor("gestor.oraculo.a@lumen.local", unidadeA);

                // --- Massa controlada na Unidade A ---
                // 1. REAL, ABERTO, P1 (ALTA) aberto há 3h => estourado (> 2h)
                inserirChamado(unidadeA, categoria, solicitante, lideranca, OrigemDado.REAL,
                    StatusChamado.ABERTO, Prioridade.ALTA, agora.minus(3, ChronoUnit.HOURS), null, null);

                // 2. REAL, EM_ATENDIMENTO, P2 (MEDIA) aberto há 1h => dentro do prazo (< 8h)
                inserirChamado(unidadeA, categoria, solicitante, lideranca, OrigemDado.REAL,
                    StatusChamado.EM_ATENDIMENTO, Prioridade.MEDIA, agora.minus(1, ChronoUnit.HOURS), null, null);

                // 3. REAL, RESOLVIDO, P1 (ALTA) aberto há 4h, 1ª resposta 10min (600s), resolvido em 1h (DENTRO)
                inserirChamado(unidadeA, categoria, solicitante, lideranca, OrigemDado.REAL,
                    StatusChamado.RESOLVIDO, Prioridade.ALTA, agora.minus(4, ChronoUnit.HOURS),
                    agora.minus(4, ChronoUnit.HOURS).plusSeconds(600),
                    agora.minus(3, ChronoUnit.HOURS));

                // 4. REAL, RESOLVIDO, P1 (ALTA) aberto há 5h, 1ª resposta 20min (1200s), resolvido em 3h (FORA)
                inserirChamado(unidadeA, categoria, solicitante, lideranca, OrigemDado.REAL,
                    StatusChamado.RESOLVIDO, Prioridade.ALTA, agora.minus(5, ChronoUnit.HOURS),
                    agora.minus(5, ChronoUnit.HOURS).plusSeconds(1200),
                    agora.minus(2, ChronoUnit.HOURS));

                // 5. REAL, ABERTO, SEM PRIORIDADE
                inserirChamado(unidadeA, categoria, solicitante, lideranca, OrigemDado.REAL,
                    StatusChamado.ABERTO, null, agora.minus(30, ChronoUnit.MINUTES), null, null);

                // 6. REAL, CANCELADO, P3 (não deve entrar na rosca de prioridades ativas)
                inserirChamado(unidadeA, categoria, solicitante, lideranca, OrigemDado.REAL,
                    StatusChamado.CANCELADO, Prioridade.BAIXA, agora.minus(2, ChronoUnit.HOURS), null, null);

                // 7. TESTE, ABERTO, P1 (não deve entrar em nenhum agregado HU23)
                inserirChamado(unidadeA, categoria, solicitante, lideranca, OrigemDado.TESTE,
                    StatusChamado.ABERTO, Prioridade.ALTA, agora.minus(5, ChronoUnit.HOURS), null, null);

                // --- Massa controlada na Unidade B ---
                // 8. REAL, ABERTO, P3 (BAIXA) aberto há 1h
                inserirChamado(unidadeB, categoria, solicitante, lideranca, OrigemDado.REAL,
                    StatusChamado.ABERTO, Prioridade.BAIXA, agora.minus(1, ChronoUnit.HOURS), null, null);

                entityManager.flush();

                // 1) Cenário LIDERANCA_TI filtrando Unidade A (para isolar de eventual dado pré-existente no banco)
                autenticarComo(lideranca);
                DashboardResumoResponse resumoA = painelService.obterResumo(inicio, fim, unidadeA.getId(), null);
                assertEquals(3L, resumoA.totalEmAberto()); // #1, #2, #5
                assertEquals(1L, resumoA.totalEstourados()); // #1
                assertEquals(2L, resumoA.totalResolvidosAvaliados()); // #3, #4
                assertEquals(50.0, resumoA.percentualResolvidoNoPrazo()); // 1 de 2
                assertEquals(900.0, resumoA.tempoMedioPrimeiraRespostaSegundos()); // (600 + 1200)/2
                assertEquals(7200.0, resumoA.tempoMedioResolucaoSegundos()); // (3600 + 10800)/2

                DistribuicaoPrioridadesResponse roscaA = painelService.obterDistribuicaoPrioridades(
                    inicio, fim, unidadeA.getId(), null
                );
                assertEquals(5L, roscaA.totalGeral()); // #1..#5 (exclui #6 cancelado e #7 TESTE)
                assertEquals(3L, roscaA.itens().get(0).quantidade()); // P1: #1, #3, #4 -> 60%
                assertEquals(60.0, roscaA.itens().get(0).percentual());
                assertEquals(1L, roscaA.itens().get(1).quantidade()); // P2: #2 -> 20%
                assertEquals(0L, roscaA.itens().get(2).quantidade()); // P3: 0%
                assertEquals(1L, roscaA.itens().get(3).quantidade()); // SEM_PRIORIDADE: #5 -> 20%

                VolumeBarrasResponse barrasUnidade = painelService.obterVolumeBarras(
                    inicio, fim, unidadeA.getId(), null, AgrupamentoVolumeBarras.UNIDADE
                );
                assertEquals(6L, barrasUnidade.totalGeral()); // #1..#6 (exclui TESTE)
                assertEquals(1, barrasUnidade.itens().size());
                assertEquals(100.0, barrasUnidade.itens().get(0).incidenciaPercentual());

                // 2) Cenário GESTOR_UNIDADE (Unidade A)
                autenticarComo(gestorA);
                DashboardResumoResponse resumoGestor = painelService.obterResumo(inicio, fim, null, null);
                assertEquals(unidadeA.getId(), resumoGestor.periodo().unidadeIdEfetivo());
                assertEquals(3L, resumoGestor.totalEmAberto());
                assertEquals(1L, resumoGestor.totalEstourados());

                // Tentativa de consultar Unidade B deve falhar com AccessDeniedException
                assertThrows(
                    AccessDeniedException.class,
                    () -> painelService.obterResumo(inicio, fim, unidadeB.getId(), null)
                );
                assertTrue(resumoGestor.periodo().unidadeNomeEfetivo().contains("Oráculo A"));
            } finally {
                SecurityContextHolder.clearContext();
            }
        });
    }

    private void autenticarComo(Usuario usuario) {
        var auth = new UsernamePasswordAuthenticationToken(
            usuario.getEmail(),
            null,
            List.of(new SimpleGrantedAuthority("ROLE_" + usuario.getPerfil().name()))
        );
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    private Unidade criarUnidade(String nome, String ident) {
        Unidade u = new Unidade();
        u.setNome(nome);
        u.setIdentificacao(ident + "-" + UUID.randomUUID().toString().substring(0, 4));
        u.setLocalizacao("Rua Teste");
        u.setAtivo(true);
        return unidadeRepository.save(u);
    }

    private Solicitante criarSolicitante() {
        Solicitante s = new Solicitante();
        s.setNome("Solicitante Oráculo");
        s.setEmail("oraculo." + UUID.randomUUID().toString().substring(0, 6) + "@lumen.local");
        return solicitanteRepository.save(s);
    }

    private Usuario criarGestor(String email, Unidade unidade) {
        Usuario u = new Usuario();
        u.setNome("Gestor Oráculo");
        u.setEmail(email);
        u.setSenhaHash("$2a$10$wP24GU5mL0ysN//Ga3xCOusMZmd/oxAXXqlRX4XQtK7LUhWPLYAa.");
        u.setPerfil(PerfilUsuario.GESTOR_UNIDADE);
        u.setUnidade(unidade);
        u.setAtivo(true);
        return usuarioRepository.save(u);
    }

    private void inserirChamado(
        Unidade unidade,
        Categoria categoria,
        Solicitante solicitante,
        Usuario autor,
        OrigemDado origem,
        StatusChamado status,
        Prioridade prioridade,
        Instant abertoEm,
        Instant primeiraRespostaEm,
        Instant resolvidoEm
    ) {
        Chamado c = new Chamado();
        c.setCodigo("LUM-2026-" + String.format("%06d", ThreadLocalRandom.current().nextInt(100000, 999999)));
        c.setUnidade(unidade);
        c.setCategoria(categoria);
        c.setSolicitante(solicitante);
        c.setCriadoPor(autor);
        c.setCanalOrigem(CanalOrigem.LIGACAO);
        c.setDescricao("Chamado controlado para validação matemática da HU23.");
        c.setOrigemDado(origem);
        c.setStatus(status);
        c.setPrioridadeSugerida(prioridade);
        c.setPrioridadeFinal(prioridade);
        c.setAbertoEm(abertoEm);
        c.setPrimeiraRespostaEm(primeiraRespostaEm);
        c.setResolvidoEm(resolvidoEm);
        if (status == StatusChamado.RESOLVIDO) {
            c.setResolucao("Resolvido no cenário de teste controlado.");
        }
        if (status == StatusChamado.CANCELADO) {
            c.setMotivoCancelamento("Cancelado no cenário de teste.");
        }
        chamadoRepository.save(c);
    }
}
