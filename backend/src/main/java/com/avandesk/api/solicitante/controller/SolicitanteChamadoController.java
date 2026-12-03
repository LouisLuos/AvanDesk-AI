package com.avandesk.api.solicitante.controller;

import com.avandesk.api.chamado.dto.ChamadoResponse;
import com.avandesk.api.core.dto.ApiResponse;
import com.avandesk.api.solicitante.dto.MensagemPortalRequest;
import com.avandesk.api.solicitante.dto.MensagemPortalResponse;
import com.avandesk.api.solicitante.dto.SolicitanteChamadoDetalheResponse;
import com.avandesk.api.solicitante.dto.SolicitanteChamadoRequest;
import com.avandesk.api.solicitante.dto.SolicitanteListaChamadosResponse;
import com.avandesk.api.solicitante.dto.SolicitanteOpcoesResponse;
import com.avandesk.api.solicitante.service.SolicitanteChamadoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/solicitante")
@PreAuthorize("hasRole('SOLICITANTE')")
@RequiredArgsConstructor
@Tag(name = "Portal do Solicitante", description = "Módulo dedicado ao solicitante: abertura, Meus Chamados e chat texto (HU18)")
public class SolicitanteChamadoController {

    private final SolicitanteChamadoService solicitanteChamadoService;

    @GetMapping("/opcoes")
    @Operation(summary = "Lista unidades, categorias e sistemas ativos para abertura de chamado pelo solicitante")
    public ResponseEntity<ApiResponse<SolicitanteOpcoesResponse>> opcoes() {
        return ResponseEntity.ok(ApiResponse.sucesso(
            HttpStatus.OK, "Opções carregadas com sucesso", solicitanteChamadoService.obterOpcoes()));
    }

    @GetMapping("/chamados")
    @Operation(summary = "Lista apenas os chamados pertencentes ao solicitante autenticado (HU18)")
    public ResponseEntity<ApiResponse<SolicitanteListaChamadosResponse>> listar(
        @RequestParam(name = "page", defaultValue = "0") int pagina,
        @RequestParam(name = "size", defaultValue = "20") int tamanho
    ) {
        return ResponseEntity.ok(ApiResponse.sucesso(
            HttpStatus.OK, "Chamados do solicitante recuperados",
            solicitanteChamadoService.listarMeusChamados(pagina, tamanho)));
    }

    @PostMapping("/chamados")
    @Operation(summary = "Abre um novo chamado via Portal Web (canal PORTAL)")
    public ResponseEntity<ApiResponse<ChamadoResponse>> abrirChamado(
        @Valid @RequestBody SolicitanteChamadoRequest request
    ) {
        ChamadoResponse criado = solicitanteChamadoService.abrirChamado(request);
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.sucesso(HttpStatus.CREATED, "Chamado aberto com sucesso", criado));
    }

    @GetMapping("/chamados/{id}")
    @Operation(summary = "Consulta detalhe higienizado de um chamado do solicitante (404 anti-IDOR)")
    public ResponseEntity<ApiResponse<SolicitanteChamadoDetalheResponse>> detalhar(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.sucesso(
            HttpStatus.OK, "Chamado recuperado com sucesso", solicitanteChamadoService.detalharMeuChamado(id)));
    }

    @GetMapping("/chamados/{id}/mensagens")
    @Operation(summary = "Lista apenas mensagens públicas (interna=false) da conversa do chamado (HU18)")
    public ResponseEntity<ApiResponse<List<MensagemPortalResponse>>> listarMensagens(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.sucesso(
            HttpStatus.OK, "Mensagens recuperadas com sucesso", solicitanteChamadoService.listarMensagens(id)));
    }

    @PostMapping("/chamados/{id}/mensagens")
    @Operation(summary = "Envia mensagem de texto do solicitante na thread (destrava AGUARDANDO/SOLICITANTE ou reabre RESOLVIDO)")
    public ResponseEntity<ApiResponse<SolicitanteChamadoDetalheResponse>> enviarMensagem(
        @PathVariable UUID id,
        @Valid @RequestBody MensagemPortalRequest request
    ) {
        SolicitanteChamadoDetalheResponse atualizado = solicitanteChamadoService.enviarMensagem(id, request);
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.sucesso(HttpStatus.CREATED, "Mensagem enviada com sucesso", atualizado));
    }

    @PostMapping("/chamados/{id}/confirmar-resolucao")
    @Operation(summary = "Solicitante confirma a solução quando RESOLVIDO, movendo o chamado para FECHADO (RN20)")
    public ResponseEntity<ApiResponse<SolicitanteChamadoDetalheResponse>> confirmarResolucao(@PathVariable UUID id) {
        SolicitanteChamadoDetalheResponse atualizado = solicitanteChamadoService.confirmarResolucao(id);
        return ResponseEntity.ok(ApiResponse.sucesso(
            HttpStatus.OK, "Solução confirmada e chamado fechado com sucesso", atualizado));
    }
}
