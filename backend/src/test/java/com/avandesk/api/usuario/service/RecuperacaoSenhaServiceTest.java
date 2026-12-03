package com.avandesk.api.usuario.service;

import com.avandesk.api.core.exception.RegraNegocioException;
import com.avandesk.api.core.exception.TokenVerificacaoInvalidoException;
import com.avandesk.api.core.exception.TokenVerificacaoInvalidoException.Motivo;
import com.avandesk.api.usuario.entity.PerfilUsuario;
import com.avandesk.api.usuario.entity.StatusConta;
import com.avandesk.api.usuario.entity.TokenRecuperacaoSenha;
import com.avandesk.api.usuario.entity.Usuario;
import com.avandesk.api.usuario.repository.TokenRecuperacaoSenhaRepository;
import com.avandesk.api.usuario.repository.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RecuperacaoSenhaServiceTest {

    @Mock private TokenRecuperacaoSenhaRepository tokenRepository;
    @Mock private UsuarioRepository usuarioRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private ApplicationEventPublisher eventPublisher;

    private RecuperacaoSenhaService service;
    private Usuario usuarioAtivo;

    @BeforeEach
    void configurar() {
        service = new RecuperacaoSenhaService(tokenRepository, usuarioRepository, passwordEncoder, eventPublisher);

        usuarioAtivo = new Usuario();
        usuarioAtivo.setId(UUID.randomUUID());
        usuarioAtivo.setNome("Ana Souza");
        usuarioAtivo.setEmail("ana.souza@lumen.local");
        usuarioAtivo.setPerfil(PerfilUsuario.ANALISTA_SUPORTE);
        usuarioAtivo.setAtivo(true);
        usuarioAtivo.setStatusConta(StatusConta.ATIVA);
    }

    @Test
    void deveEmitirTokenRevogarAnterioresEPublicarEventoParaUsuarioAtivo() {
        TokenRecuperacaoSenha anterior = new TokenRecuperacaoSenha(
            usuarioAtivo, "a".repeat(64), Instant.now().minusSeconds(120), Instant.now().plusSeconds(3000));
        when(usuarioRepository.findByEmail("ana.souza@lumen.local")).thenReturn(Optional.of(usuarioAtivo));
        when(tokenRepository.findFirstByUsuarioIdOrderByCriadoEmDesc(usuarioAtivo.getId())).thenReturn(Optional.of(anterior));
        when(tokenRepository.abertosDoUsuario(usuarioAtivo.getId())).thenReturn(List.of(anterior));

        service.solicitar("  Ana.Souza@lumen.local ");

        assertThat(anterior.revogado()).isTrue();
        verify(tokenRepository).save(any(TokenRecuperacaoSenha.class));

        ArgumentCaptor<RecuperacaoSenhaSolicitada> eventoCaptor = ArgumentCaptor.forClass(RecuperacaoSenhaSolicitada.class);
        verify(eventPublisher).publishEvent(eventoCaptor.capture());
        assertThat(eventoCaptor.getValue().email()).isEqualTo("ana.souza@lumen.local");
        assertThat(eventoCaptor.getValue().token()).isNotBlank();
    }

    @Test
    void naoDeveEmitirTokenQuandoEmailNaoExisteOuDentroDoCooldown() {
        when(usuarioRepository.findByEmail("inexistente@lumen.local")).thenReturn(Optional.empty());
        service.solicitar("inexistente@lumen.local");
        verifyNoInteractions(tokenRepository, eventPublisher);

        TokenRecuperacaoSenha recente = new TokenRecuperacaoSenha(
            usuarioAtivo, "b".repeat(64), Instant.now().minusSeconds(10), Instant.now().plusSeconds(3590));
        when(usuarioRepository.findByEmail("ana.souza@lumen.local")).thenReturn(Optional.of(usuarioAtivo));
        when(tokenRepository.findFirstByUsuarioIdOrderByCriadoEmDesc(usuarioAtivo.getId())).thenReturn(Optional.of(recente));

        service.solicitar("ana.souza@lumen.local");
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void deveRedefinirSenhaComTokenValidoEMarcarTokenComoUtilizado() {
        String tokenBruto = "token-valido-123";
        TokenRecuperacaoSenha registro = new TokenRecuperacaoSenha(
            usuarioAtivo, TokenVerificacaoService.hash(tokenBruto), Instant.now().minusSeconds(30), Instant.now().plusSeconds(3570));
        when(tokenRepository.travarPorHash(TokenVerificacaoService.hash(tokenBruto))).thenReturn(Optional.of(registro));
        when(passwordEncoder.encode("NovaSenha@2026")).thenReturn("hash-bcrypt");

        service.redefinir(tokenBruto, "NovaSenha@2026");

        assertThat(registro.utilizado()).isTrue();
        assertThat(usuarioAtivo.getSenhaHash()).isEqualTo("hash-bcrypt");
    }

    @Test
    void deveRejeitarSenhaFracaSemConsultarBanco() {
        assertThatThrownBy(() -> service.redefinir("qualquer-token", "fraca"))
            .isInstanceOf(RegraNegocioException.class)
            .hasMessageContaining("nova senha");
        verifyNoInteractions(tokenRepository, passwordEncoder);
    }

    @Test
    void deveRejeitarTokenExpiradoOuJaUtilizadoComMotivoEstruturado() {
        String tokenExpirado = "token-expirado";
        TokenRecuperacaoSenha expirado = new TokenRecuperacaoSenha(
            usuarioAtivo, TokenVerificacaoService.hash(tokenExpirado), Instant.now().minusSeconds(4000), Instant.now().minusSeconds(10));
        when(tokenRepository.travarPorHash(TokenVerificacaoService.hash(tokenExpirado))).thenReturn(Optional.of(expirado));

        assertThatThrownBy(() -> service.redefinir(tokenExpirado, "NovaSenha@2026"))
            .isInstanceOf(TokenVerificacaoInvalidoException.class)
            .extracting("motivo")
            .isEqualTo(Motivo.TOKEN_EXPIRADO);

        String tokenUsado = "token-usado";
        TokenRecuperacaoSenha usado = new TokenRecuperacaoSenha(
            usuarioAtivo, TokenVerificacaoService.hash(tokenUsado), Instant.now().minusSeconds(60), Instant.now().plusSeconds(3500));
        usado.marcarUtilizado(Instant.now().minusSeconds(5));
        when(tokenRepository.travarPorHash(TokenVerificacaoService.hash(tokenUsado))).thenReturn(Optional.of(usado));

        assertThatThrownBy(() -> service.redefinir(tokenUsado, "NovaSenha@2026"))
            .isInstanceOf(TokenVerificacaoInvalidoException.class)
            .extracting("motivo")
            .isEqualTo(Motivo.TOKEN_UTILIZADO);
    }
}
