package com.avandesk.api.chamado.controller;

import com.avandesk.api.catalogo.dto.CategoriaResponse;
import com.avandesk.api.chamado.dto.ChamadoDetalheResponse;
import com.avandesk.api.chamado.dto.ChamadoRequest;
import com.avandesk.api.chamado.dto.ChamadoResponse;
import com.avandesk.api.chamado.dto.ChamadoResumoResponse;
import com.avandesk.api.chamado.dto.EventoHistoricoResponse;
import com.avandesk.api.chamado.dto.FilaChamadosResponse;
import com.avandesk.api.chamado.dto.FiltroChamados;
import com.avandesk.api.chamado.dto.PrioridadeRequest;
import com.avandesk.api.chamado.dto.RegistroContatoResponse;
import com.avandesk.api.chamado.dto.ResolucaoRequest;
import com.avandesk.api.chamado.dto.SolicitanteResponse;
import com.avandesk.api.chamado.dto.StatusRequest;
import com.avandesk.api.chamado.dto.TotalPorUnidadeResponse;
import com.avandesk.api.chamado.entity.CanalOrigem;
import com.avandesk.api.chamado.entity.DirecaoContato;
import com.avandesk.api.chamado.entity.OrigemDado;
import com.avandesk.api.chamado.entity.Prioridade;
import com.avandesk.api.chamado.entity.StatusChamado;
import com.avandesk.api.chamado.entity.TipoEvento;
import com.avandesk.api.chamado.service.ChamadoService;
import com.avandesk.api.chamado.service.FilaChamadosService;
import com.avandesk.api.core.config.SecurityConfig;
import com.avandesk.api.core.exception.OperacaoNaoPermitidaException;
import com.avandesk.api.core.exception.RecursoNaoEncontradoException;
import com.avandesk.api.core.exception.RegraNegocioException;
import com.avandesk.api.unidade.dto.UnidadeResumoResponse;
import com.avandesk.api.usuario.repository.UsuarioRepository;
import com.avandesk.api.usuario.service.JwtService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ChamadoController.class)
@Import(SecurityConfig.class)
class ChamadoControllerTest {

    private static final String CORPO_VALIDO = """
        {
          "unidade_id": "%s",
          "canal_origem": "LIGACAO",
          "categoria_id": "%s",
          "solicitante": { "nome": "Recepção Boa Viagem", "email": "Recepcao.BVG@Lumen.local", "telefone": "81999999999" },
          "descricao": "Impressora de etiquetas da coleta não imprime.",
          "registro_iniciado_em": "2026-10-22T14:29:15Z"
        }
        """.formatted(UUID.randomUUID(), UUID.randomUUID());

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ChamadoService chamadoService;

    @MockitoBean
    private FilaChamadosService filaChamadosService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private UsuarioRepository usuarioRepository;

    @Test
    @WithMockUser(roles = "ANALISTA_SUPORTE")
    void deveResponder201NoEnvelopePadraoAoRegistrar() throws Exception {
        UUID id = UUID.randomUUID();
        when(chamadoService.registrar(any(ChamadoRequest.class))).thenReturn(new ChamadoResponse(
            id, "LUM-2026-000001", StatusChamado.ABERTO, Instant.parse("2026-10-22T14:30:00Z"), OrigemDado.TESTE));

        mockMvc.perform(post("/api/v1/chamados").contentType(MediaType.APPLICATION_JSON).content(CORPO_VALIDO))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.status_code").value(201))
            .andExpect(jsonPath("$.data.id").value(id.toString()))
            .andExpect(jsonPath("$.data.codigo").value("LUM-2026-000001"))
            .andExpect(jsonPath("$.data.status").value("ABERTO"))
            .andExpect(jsonPath("$.data.origem_dado").value("TESTE"))
            .andExpect(jsonPath("$.data.data_criacao").value(endsWith("Z")));
    }

    @Test
    @WithMockUser(roles = "ANALISTA_SUPORTE")
    void deveResponder200ComDetalheContatosEHistoricoEmSnakeCase() throws Exception {
        UUID id = UUID.randomUUID();
        UUID unidadeId = UUID.randomUUID();
        UUID categoriaId = UUID.randomUUID();
        UUID contatoId = UUID.randomUUID();
        UUID eventoId = UUID.randomUUID();
        Instant abertoEm = Instant.parse("2026-10-22T14:30:00Z");

        ChamadoDetalheResponse detalhe = new ChamadoDetalheResponse(
            id,
            "LUM-2026-000001",
            StatusChamado.ABERTO,
            null,
            "Impressora de etiquetas da coleta não imprime.",
            CanalOrigem.LIGACAO,
            new UnidadeResumoResponse(unidadeId, "U.03 Boa Viagem"),
            new CategoriaResponse(categoriaId, "Equipamento de apoio"),
            null,
            new SolicitanteResponse("Recepção Boa Viagem", "recepcao.bvg@lumen.local", "+5581999999999",
                "recepcao.bvg@lumen.local"),
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            abertoEm,
            null,
            null, null, null, false,
            OrigemDado.TESTE,
            null,
            List.of(),
            List.of(new RegistroContatoResponse(
                contatoId,
                CanalOrigem.LIGACAO,
                DirecaoContato.RECEBIDO,
                "Impressora de etiquetas da coleta não imprime.",
                abertoEm,
                new SolicitanteResponse("Recepção Boa Viagem", "recepcao.bvg@lumen.local", "+5581999999999",
                    "recepcao.bvg@lumen.local"),
                "Analista Dev Um",
                null
            )),
            List.of(),
            List.of(new EventoHistoricoResponse(
                eventoId,
                TipoEvento.CHAMADO_ABERTO,
                abertoEm,
                "Analista Dev Um",
                Map.of("canal", "LIGACAO")
            ))
        );

        when(chamadoService.detalhar(id)).thenReturn(detalhe);

        mockMvc.perform(get("/api/v1/chamados/{id}", id))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status_code").value(200))
            .andExpect(jsonPath("$.data.id").value(id.toString()))
            .andExpect(jsonPath("$.data.codigo").value("LUM-2026-000001"))
            .andExpect(jsonPath("$.data.status").value("ABERTO"))
            .andExpect(jsonPath("$.data.canal_origem").value("LIGACAO"))
            .andExpect(jsonPath("$.data.unidade.nome").value("U.03 Boa Viagem"))
            .andExpect(jsonPath("$.data.responsavel").value(nullValue()))
            .andExpect(jsonPath("$.data.solicitante.email").value("recepcao.bvg@lumen.local"))
            .andExpect(jsonPath("$.data.solicitante.telefone").value("+5581999999999"))
            .andExpect(jsonPath("$.data.solicitante.contato").value("recepcao.bvg@lumen.local"))
            .andExpect(jsonPath("$.data.registros_contato[0].id").value(contatoId.toString()))
            .andExpect(jsonPath("$.data.historico[0].id_evento").value(eventoId.toString()))
            .andExpect(jsonPath("$.data.historico[0].tipo").value("CHAMADO_ABERTO"));
    }

    @Test
    @WithMockUser(roles = "SOLICITANTE")
    void deveNegarAApiInternaAoPerfilSolicitante() throws Exception {
        UUID id = UUID.randomUUID();

        mockMvc.perform(get("/api/v1/chamados/{id}", id))
            .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/chamados"))
            .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/chamados").contentType(MediaType.APPLICATION_JSON).content(CORPO_VALIDO))
            .andExpect(status().isForbidden());

        verifyNoInteractions(chamadoService, filaChamadosService);
    }

    @Test
    @WithMockUser(roles = "ANALISTA_SUPORTE")
    void deveResponder404QuandoChamadoNaoExistirAoDetalhar() throws Exception {
        UUID id = UUID.randomUUID();
        when(chamadoService.detalhar(id))
            .thenThrow(new RecursoNaoEncontradoException("Chamado não encontrado."));

        mockMvc.perform(get("/api/v1/chamados/{id}", id))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.status_code").value(404))
            .andExpect(jsonPath("$.message").value("Chamado não encontrado."));
    }

    @Test
    @WithMockUser(roles = "ANALISTA_SUPORTE")
    void deveRecusarChamadoSemUnidadeComAMensagemDoContrato() throws Exception {
        String semUnidade = CORPO_VALIDO.replaceFirst("\"unidade_id\": \"[^\"]+\",", "");

        mockMvc.perform(post("/api/v1/chamados").contentType(MediaType.APPLICATION_JSON).content(semUnidade))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("Erro de validação"))
            .andExpect(jsonPath("$.errors[0]").value("Campo 'unidade_id' é obrigatório."));

        verifyNoInteractions(chamadoService);
    }

    @Test
    @WithMockUser(roles = "ANALISTA_SUPORTE")
    void deveRecusarCategoriaAusente() throws Exception {
        String semCategoria = CORPO_VALIDO.replaceFirst("\"categoria_id\": \"[^\"]+\",", "");

        mockMvc.perform(post("/api/v1/chamados").contentType(MediaType.APPLICATION_JSON).content(semCategoria))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors[0]").value("Campo 'categoria_id' é obrigatório."));

        verifyNoInteractions(chamadoService);
    }

    @Test
    @WithMockUser(roles = "ANALISTA_SUPORTE")
    void deveRecusarDescricaoCurta() throws Exception {
        String descricaoCurta = CORPO_VALIDO.replace("Impressora de etiquetas da coleta não imprime.", "Quebrou");

        mockMvc.perform(post("/api/v1/chamados").contentType(MediaType.APPLICATION_JSON).content(descricaoCurta))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors[0]").value("Campo 'descricao' deve ter entre 10 e 2000 caracteres."));

        verifyNoInteractions(chamadoService);
    }

    @Test
    @WithMockUser(roles = "ANALISTA_SUPORTE")
    void deveRecusarChamadoSemEmailDoSolicitante() throws Exception {
        String semEmail = CORPO_VALIDO.replace("\"email\": \"Recepcao.BVG@Lumen.local\", ", "");

        mockMvc.perform(post("/api/v1/chamados").contentType(MediaType.APPLICATION_JSON).content(semEmail))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors[0]").value("Campo 'solicitante.email' é obrigatório."));

        verifyNoInteractions(chamadoService);
    }

    @Test
    @WithMockUser(roles = "ANALISTA_SUPORTE")
    void deveRecusarEmailDoSolicitanteForaDoFormato() throws Exception {
        String emailInvalido = CORPO_VALIDO.replace("Recepcao.BVG@Lumen.local", "recepcao@lumen");

        mockMvc.perform(post("/api/v1/chamados").contentType(MediaType.APPLICATION_JSON).content(emailInvalido))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors[0]").value("Campo 'solicitante.email' deve ser um e-mail válido."));

        verifyNoInteractions(chamadoService);
    }

    @Test
    @WithMockUser(roles = "ANALISTA_SUPORTE")
    void deveEntregarOEmailEmMinusculasEOTelefoneComplementarAoServico() throws Exception {
        when(chamadoService.registrar(any(ChamadoRequest.class))).thenReturn(new ChamadoResponse(
            UUID.randomUUID(), "LUM-2026-000001", StatusChamado.ABERTO, Instant.parse("2026-10-22T14:30:00Z"),
            OrigemDado.TESTE));

        mockMvc.perform(post("/api/v1/chamados").contentType(MediaType.APPLICATION_JSON).content(CORPO_VALIDO))
            .andExpect(status().isCreated());

        ArgumentCaptor<ChamadoRequest> enviado = ArgumentCaptor.forClass(ChamadoRequest.class);
        verify(chamadoService).registrar(enviado.capture());
        assertEquals("recepcao.bvg@lumen.local", enviado.getValue().solicitante().email());
        assertEquals("81999999999", enviado.getValue().solicitante().telefone());
    }

    @Test
    @WithMockUser(roles = "ANALISTA_SUPORTE")
    void deveRecusarCanalForaDaLista() throws Exception {
        String canalInvalido = CORPO_VALIDO.replace("\"LIGACAO\"", "\"OUTRO\"");

        mockMvc.perform(post("/api/v1/chamados").contentType(MediaType.APPLICATION_JSON).content(canalInvalido))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("Requisição inválida"));

        verifyNoInteractions(chamadoService);
    }

    @Test
    void deveExigirLogin() throws Exception {
        mockMvc.perform(post("/api/v1/chamados").contentType(MediaType.APPLICATION_JSON).content(CORPO_VALIDO))
            .andExpect(status().isUnauthorized());

        verifyNoInteractions(chamadoService);
    }

    // ---------- fila de chamados (HU14) ----------

    @Test
    @WithMockUser(roles = "ANALISTA_SUPORTE")
    void deveListarAFilaNoEnvelopePadraoEmSnakeCase() throws Exception {
        UUID id = UUID.randomUUID();
        ChamadoResumoResponse linha = new ChamadoResumoResponse(
            id, "LUM-2026-000162", "Impressora de etiquetas parada",
            new UnidadeResumoResponse(UUID.randomUUID(), "U.03 Boa Viagem"),
            new CategoriaResponse(UUID.randomUUID(), "Equipamento de apoio"),
            CanalOrigem.LIGACAO, StatusChamado.ABERTO, null, null, null,
            Instant.parse("2026-10-29T12:00:00Z"), null, Instant.parse("2026-10-29T12:30:00Z"));
        Map<StatusChamado, Long> totais = new EnumMap<>(StatusChamado.class);
        totais.put(StatusChamado.ABERTO, 1L);
        when(filaChamadosService.listar(any(), eq(false), eq(0), eq(20)))
            .thenReturn(new FilaChamadosResponse(List.of(linha), 0, 20, 1, 1, totais, 3L));

        mockMvc.perform(get("/api/v1/chamados"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status_code").value(200))
            .andExpect(jsonPath("$.data.itens[0].codigo").value("LUM-2026-000162"))
            .andExpect(jsonPath("$.data.itens[0].canal_origem").value("LIGACAO"))
            .andExpect(jsonPath("$.data.itens[0].responsavel").value(nullValue()))
            .andExpect(jsonPath("$.data.itens[0].aberto_em").value(endsWith("Z")))
            .andExpect(jsonPath("$.data.itens[0].atualizado_em").value("2026-10-29T12:30:00Z"))
            .andExpect(jsonPath("$.data.total_itens").value(1))
            .andExpect(jsonPath("$.data.total_paginas").value(1))
            .andExpect(jsonPath("$.data.totais_por_status.ABERTO").value(1))
            .andExpect(jsonPath("$.data.total_estourados").value(3));
    }

    @Test
    @WithMockUser(roles = "ANALISTA_SUPORTE")
    void deveRepassarTodosOsFiltrosEStatusRepetidoAoServico() throws Exception {
        UUID unidadeId = UUID.randomUUID();
        UUID responsavelId = UUID.randomUUID();
        when(filaChamadosService.listar(any(), eq(true), eq(1), eq(50))).thenReturn(paginaVazia());

        mockMvc.perform(get("/api/v1/chamados")
                .param("page", "1").param("size", "50")
                .param("status", "ABERTO").param("status", "EM_TRIAGEM")
                .param("unidade_id", unidadeId.toString())
                .param("prioridade", "ALTA")
                .param("canal_origem", "WHATSAPP")
                .param("responsavel_id", responsavelId.toString())
                .param("sem_responsavel", "true")
                .param("sem_prioridade", "true")
                .param("meus", "true")
                .param("codigo", "lum-2026-000162"))
            .andExpect(status().isOk());

        ArgumentCaptor<FiltroChamados> filtro = ArgumentCaptor.forClass(FiltroChamados.class);
        verify(filaChamadosService).listar(filtro.capture(), eq(true), eq(1), eq(50));
        assertEquals(new FiltroChamados(List.of(StatusChamado.ABERTO, StatusChamado.EM_TRIAGEM), unidadeId,
            Prioridade.ALTA, CanalOrigem.WHATSAPP, responsavelId, true, true, "lum-2026-000162"), filtro.getValue());
    }

    @Test
    @WithMockUser(roles = "ANALISTA_SUPORTE")
    void deveUsarPagina0Tamanho20ESemFiltrosPorPadrao() throws Exception {
        when(filaChamadosService.listar(any(), eq(false), eq(0), eq(20))).thenReturn(paginaVazia());

        mockMvc.perform(get("/api/v1/chamados")).andExpect(status().isOk());

        verify(filaChamadosService).listar(
            new FiltroChamados(null, null, null, null, null, false, false, null), false, 0, 20);
    }

    @Test
    @WithMockUser(roles = "ANALISTA_SUPORTE")
    void deveRecusarStatusInexistenteCom400() throws Exception {
        mockMvc.perform(get("/api/v1/chamados").param("status", "XPTO"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.status_code").value(400))
            .andExpect(jsonPath("$.message").value("Requisição inválida"));

        verifyNoInteractions(filaChamadosService);
    }

    @Test
    @WithMockUser(roles = "ANALISTA_SUPORTE")
    void deveRecusarUnidadeQueNaoEUuidCom400() throws Exception {
        mockMvc.perform(get("/api/v1/chamados").param("unidade_id", "boa-viagem"))
            .andExpect(status().isBadRequest());

        verifyNoInteractions(filaChamadosService);
    }

    @Test
    @WithMockUser(roles = "ANALISTA_SUPORTE")
    void deveDevolver400DoServicoQuandoOTamanhoEstaForaDoLimite() throws Exception {
        when(filaChamadosService.listar(any(), eq(false), eq(0), eq(500)))
            .thenThrow(new RegraNegocioException("O parâmetro 'size' deve estar entre 1 e 100."));

        mockMvc.perform(get("/api/v1/chamados").param("size", "500"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors[0]").value("O parâmetro 'size' deve estar entre 1 e 100."));
    }

    @Test
    void deveExigirLoginParaListar() throws Exception {
        mockMvc.perform(get("/api/v1/chamados")).andExpect(status().isUnauthorized());

        verifyNoInteractions(filaChamadosService);
    }

    @Test
    @WithMockUser(roles = "ANALISTA_SUPORTE")
    void deveAtribuirResponsavelComSucessoAoEnviarSnakeCase() throws Exception {
        UUID chamadoId = UUID.randomUUID();
        UUID analistaId = UUID.randomUUID();
        when(chamadoService.atribuirResponsavel(eq(chamadoId), eq(analistaId))).thenReturn(mock(ChamadoDetalheResponse.class));

        mockMvc.perform(patch("/api/v1/chamados/{id}/responsavel", chamadoId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"responsavel_id": "%s"}
                    """.formatted(analistaId)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status_code").value(200))
            .andExpect(jsonPath("$.message").value("Responsável atribuído com sucesso"));

        verify(chamadoService).atribuirResponsavel(chamadoId, analistaId);
    }

    @Test
    @WithMockUser(roles = "ANALISTA_SUPORTE")
    void deveAlterarStatusComSucesso() throws Exception {
        UUID chamadoId = UUID.randomUUID();
        when(chamadoService.alterarStatus(eq(chamadoId), any(StatusRequest.class))).thenReturn(mock(ChamadoDetalheResponse.class));

        mockMvc.perform(patch("/api/v1/chamados/{id}/status", chamadoId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"status": "EM_TRIAGEM"}
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status_code").value(200))
            .andExpect(jsonPath("$.message").value("Status do chamado atualizado com sucesso"));

        verify(chamadoService).alterarStatus(eq(chamadoId), any(StatusRequest.class));
    }

    @Test
    @WithMockUser(roles = "ANALISTA_SUPORTE")
    void deveResolverChamadoComSucessoAoEnviarSnakeCase() throws Exception {
        UUID chamadoId = UUID.randomUUID();
        when(chamadoService.resolver(eq(chamadoId), any(ResolucaoRequest.class)))
            .thenReturn(mock(ChamadoDetalheResponse.class));

        mockMvc.perform(patch("/api/v1/chamados/{id}/resolucao", chamadoId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "resolucao": "Cabo de rede substituído na bancada.",
                      "causa_raiz": "Conector RJ45 oxidado.",
                      "possivel_recorrencia": true
                    }
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status_code").value(200))
            .andExpect(jsonPath("$.message").value("Chamado resolvido com sucesso"));

        verify(chamadoService).resolver(
            chamadoId,
            new ResolucaoRequest("Cabo de rede substituído na bancada.", "Conector RJ45 oxidado.", true)
        );
    }

    @Test
    @WithMockUser(roles = "ANALISTA_SUPORTE")
    void deveRecusarResolucaoComMenosDeDezCaracteresCom400() throws Exception {
        UUID chamadoId = UUID.randomUUID();

        mockMvc.perform(patch("/api/v1/chamados/{id}/resolucao", chamadoId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"resolucao": "Curta"}
                    """))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.status_code").value(400))
            .andExpect(jsonPath("$.message").value("Erro de validação"))
            .andExpect(jsonPath("$.errors[0]").value("Campo 'resolucao' deve ter entre 10 e 2000 caracteres."));

        verifyNoInteractions(chamadoService);
    }

    @Test
    @WithMockUser(roles = "ANALISTA_SUPORTE")
    void deveDevolver422QuandoResolucaoNaoPermitidaPeloStatus() throws Exception {
        UUID chamadoId = UUID.randomUUID();
        when(chamadoService.resolver(eq(chamadoId), any(ResolucaoRequest.class)))
            .thenThrow(new OperacaoNaoPermitidaException("Não é possível ir de ABERTO para RESOLVIDO."));

        mockMvc.perform(patch("/api/v1/chamados/{id}/resolucao", chamadoId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"resolucao": "Cabo de rede substituído na bancada."}
                    """))
            .andExpect(status().is(422))
            .andExpect(jsonPath("$.status_code").value(422))
            .andExpect(jsonPath("$.message").value("Operação não permitida"))
            .andExpect(jsonPath("$.errors[0]").value("Não é possível ir de ABERTO para RESOLVIDO."));
    }

    @Test
    @WithMockUser(roles = "ANALISTA_SUPORTE")
    void deveRepassarMotivoReaberturaEmSnakeCaseAoReabrirChamado() throws Exception {
        UUID chamadoId = UUID.randomUUID();
        when(chamadoService.alterarStatus(eq(chamadoId), any(StatusRequest.class)))
            .thenReturn(mock(ChamadoDetalheResponse.class));

        mockMvc.perform(patch("/api/v1/chamados/{id}/status", chamadoId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "status": "REABERTO",
                      "motivo_reabertura": "Problema voltou a ocorrer no turno da tarde."
                    }
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status_code").value(200))
            .andExpect(jsonPath("$.message").value("Status do chamado atualizado com sucesso"));

        verify(chamadoService).alterarStatus(
            chamadoId,
            new StatusRequest(StatusChamado.REABERTO, null, null, "Problema voltou a ocorrer no turno da tarde.")
        );
    }

    @Test
    @WithMockUser(roles = "ANALISTA_SUPORTE")
    void deveDefinirPrioridadeComSucesso() throws Exception {
        UUID chamadoId = UUID.randomUUID();
        when(chamadoService.definirPrioridade(eq(chamadoId), any(PrioridadeRequest.class)))
            .thenReturn(mock(ChamadoDetalheResponse.class));

        mockMvc.perform(patch("/api/v1/chamados/{id}/prioridade", chamadoId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "severidade": 2,
                      "urgencia": 3,
                      "impacto_operacional": 2,
                      "prioridade_final": "ALTA",
                      "justificativa_prioridade": "Setor crítico de triagem médica."
                    }
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status_code").value(200))
            .andExpect(jsonPath("$.message").value("Prioridade do chamado definida com sucesso"));

        verify(chamadoService).definirPrioridade(eq(chamadoId), any(PrioridadeRequest.class));
    }

    @Test
    @WithMockUser(roles = "ANALISTA_SUPORTE")
    void deveRejeitarPrioridadeComNotasForaDoRange() throws Exception {
        UUID chamadoId = UUID.randomUUID();

        mockMvc.perform(patch("/api/v1/chamados/{id}/prioridade", chamadoId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "severidade": 4,
                      "urgencia": 0,
                      "impacto_operacional": 1
                    }
                    """))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.status_code").value(400));

        verifyNoInteractions(chamadoService);
    }

    @Test
    @WithMockUser(roles = "ANALISTA_SUPORTE")
    void deveRetornarTotaisPorUnidadeEmSnakeCase() throws Exception {
        UUID unidadeId = UUID.randomUUID();
        when(filaChamadosService.totaisPorUnidade(30)).thenReturn(List.of(new TotalPorUnidadeResponse(unidadeId, 7L)));

        mockMvc.perform(get("/api/v1/chamados/totais-por-unidade"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status_code").value(200))
            .andExpect(jsonPath("$.data[0].unidade_id").value(unidadeId.toString()))
            .andExpect(jsonPath("$.data[0].total").value(7));

        verify(filaChamadosService).totaisPorUnidade(30);
    }

    @Test
    @WithMockUser(roles = "GESTOR_UNIDADE")
    void devePermitirLeituraNaFilaEBloquearMutacoesParaGestorDeUnidade() throws Exception {
        UUID chamadoId = UUID.randomUUID();
        when(filaChamadosService.listar(any(), eq(false), eq(0), eq(20))).thenReturn(paginaVazia());

        mockMvc.perform(get("/api/v1/chamados"))
            .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/chamados")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
            .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/v1/chamados/{id}/responsavel", chamadoId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"responsavel_id\":\"%s\"}".formatted(UUID.randomUUID())))
            .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/v1/chamados/{id}/status", chamadoId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"EM_TRIAGEM\"}"))
            .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/v1/chamados/{id}/prioridade", chamadoId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"severidade\":3,\"urgencia\":3,\"impacto_operacional\":3}"))
            .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/chamados/{id}/contatos", chamadoId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"canal\":\"PORTAL\",\"conteudo\":\"teste\"}"))
            .andExpect(status().isForbidden());

        verifyNoInteractions(chamadoService);
    }

    private static FilaChamadosResponse paginaVazia() {
        return new FilaChamadosResponse(List.of(), 0, 20, 0, 0, new EnumMap<>(StatusChamado.class), 0L);
    }
}
