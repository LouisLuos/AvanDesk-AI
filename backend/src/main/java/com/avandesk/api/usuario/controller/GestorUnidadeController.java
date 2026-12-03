package com.avandesk.api.usuario.controller;

import com.avandesk.api.core.dto.ApiResponse;
import com.avandesk.api.usuario.dto.GestorUnidadeCadastradoResponse;
import com.avandesk.api.usuario.dto.GestorUnidadeRequest;
import com.avandesk.api.usuario.dto.GestorUnidadeResponse;
import com.avandesk.api.usuario.service.GestorUnidadeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/gestores-unidade")
@PreAuthorize("hasRole('LIDERANCA_TI')")
@RequiredArgsConstructor
@Tag(name = "Gestores de Unidade", description = "Cadastro e gestão de gestores de unidade pela Liderança de TI")
public class GestorUnidadeController {

    private final GestorUnidadeService gestorUnidadeService;

    @GetMapping
    @Operation(summary = "Lista os gestores de unidade cadastrados")
    public ResponseEntity<ApiResponse<List<GestorUnidadeResponse>>> listar(
        @RequestParam(required = false) Boolean ativo
    ) {
        return ResponseEntity.ok(ApiResponse.sucesso(
            HttpStatus.OK, "Gestores de unidade recuperados com sucesso", gestorUnidadeService.listar(ativo)));
    }

    @PostMapping
    @Operation(summary = "Cadastra um gestor de unidade vinculado a uma unidade ativa com senha temporária")
    public ResponseEntity<ApiResponse<GestorUnidadeCadastradoResponse>> cadastrar(
        @Valid @RequestBody GestorUnidadeRequest request
    ) {
        GestorUnidadeCadastradoResponse criado = gestorUnidadeService.cadastrar(request);
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.sucesso(HttpStatus.CREATED, "Gestor de unidade cadastrado com sucesso", criado));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Edita dados e unidade vinculada de um gestor de unidade")
    public ResponseEntity<ApiResponse<GestorUnidadeResponse>> editar(
        @PathVariable UUID id,
        @Valid @RequestBody GestorUnidadeRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.sucesso(
            HttpStatus.OK, "Gestor de unidade atualizado com sucesso", gestorUnidadeService.editar(id, request)));
    }

    @PatchMapping("/{id}/desativar")
    @Operation(summary = "Desativa um gestor de unidade")
    public ResponseEntity<ApiResponse<GestorUnidadeResponse>> desativar(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.sucesso(
            HttpStatus.OK, "Gestor de unidade desativado com sucesso", gestorUnidadeService.desativar(id)));
    }

    @PatchMapping("/{id}/reativar")
    @Operation(summary = "Reativa um gestor de unidade")
    public ResponseEntity<ApiResponse<GestorUnidadeResponse>> reativar(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.sucesso(
            HttpStatus.OK, "Gestor de unidade reativado com sucesso", gestorUnidadeService.reativar(id)));
    }
}
