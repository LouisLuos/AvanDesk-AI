package com.avandesk.api.usuario.controller;

import com.avandesk.api.core.dto.ApiResponse;
import com.avandesk.api.usuario.dto.RedefinirSenhaRequest;
import com.avandesk.api.usuario.dto.SolicitarRecuperacaoSenhaRequest;
import com.avandesk.api.usuario.service.RecuperacaoSenhaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
@Tag(name = "Autenticação", description = "Endpoints de login, controle de sessão e recuperação de senha")
public class RecuperacaoSenhaController {

    private final RecuperacaoSenhaService recuperacaoSenhaService;

    @PostMapping("/esqueci-senha")
    @Operation(
        summary = "Solicita o envio do link de recuperação de senha",
        description = "Público. Sempre responde 202 com a mesma mensagem neutra para evitar enumeração de contas. "
            + "Respeita intervalo de 60s entre envios e revoga links anteriores do mesmo usuário."
    )
    public ResponseEntity<ApiResponse<Void>> esqueciSenha(
        @Valid @RequestBody SolicitarRecuperacaoSenhaRequest request
    ) {
        recuperacaoSenhaService.solicitar(request.email());
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(ApiResponse.sucesso(
            HttpStatus.ACCEPTED,
            "Se houver uma conta ativa com este e-mail, enviamos um link para redefinir sua senha.",
            null
        ));
    }

    @PostMapping("/redefinir-senha")
    @Operation(
        summary = "Redefine a senha do usuário usando o token enviado por e-mail",
        description = "Público. Exige senha forte (PoliticaSenhaForte) e token válido de uso único. "
            + "Responde 200; 400 para senha fraca; 422 com errors[0] = TOKEN_INVALIDO, TOKEN_UTILIZADO, "
            + "TOKEN_SUBSTITUIDO ou TOKEN_EXPIRADO."
    )
    public ResponseEntity<ApiResponse<Void>> redefinirSenha(
        @Valid @RequestBody RedefinirSenhaRequest request
    ) {
        recuperacaoSenhaService.redefinir(request.token(), request.novaSenha());
        return ResponseEntity.ok(ApiResponse.sucesso(
            HttpStatus.OK,
            "Senha redefinida com sucesso. Agora você já pode entrar com a nova senha.",
            null
        ));
    }
}
