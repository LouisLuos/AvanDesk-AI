package com.avandesk.api.usuario.service;

import com.avandesk.api.core.exception.ConflitoException;
import com.avandesk.api.core.exception.RecursoNaoEncontradoException;
import com.avandesk.api.unidade.entity.Unidade;
import com.avandesk.api.unidade.service.UnidadeService;
import com.avandesk.api.usuario.dto.GestorUnidadeCadastradoResponse;
import com.avandesk.api.usuario.dto.GestorUnidadeRequest;
import com.avandesk.api.usuario.entity.PerfilUsuario;
import com.avandesk.api.usuario.entity.StatusConta;
import com.avandesk.api.usuario.entity.Usuario;
import com.avandesk.api.usuario.repository.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GestorUnidadeServiceTest {

    @Mock private UsuarioRepository usuarioRepository;
    @Mock private UnidadeService unidadeService;
    @Mock private UsuarioService usuarioService;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private GeradorSenhaTemporaria geradorSenhaTemporaria;

    @InjectMocks
    private GestorUnidadeService service;

    private Unidade unidade;

    @BeforeEach
    void setUp() {
        unidade = new Unidade();
        unidade.setId(UUID.randomUUID());
        unidade.setNome("U.03 Boa Viagem");
        unidade.setAtivo(true);
    }

    @Test
    void deveCadastrarGestorComUnidadeAtivaESenhaTemporaria() {
        when(usuarioService.normalizarEmail("carla@lumen.local")).thenReturn("carla@lumen.local");
        when(usuarioRepository.existsByEmail("carla@lumen.local")).thenReturn(false);
        when(unidadeService.obterAtivaParaNovoChamado(unidade.getId())).thenReturn(unidade);
        when(geradorSenhaTemporaria.gerar()).thenReturn("Temp#1234");
        when(passwordEncoder.encode("Temp#1234")).thenReturn("hash");
        when(usuarioRepository.save(any(Usuario.class))).thenAnswer(inv -> {
            Usuario u = inv.getArgument(0);
            u.setId(UUID.randomUUID());
            return u;
        });

        GestorUnidadeCadastradoResponse resp = service.cadastrar(
            new GestorUnidadeRequest("Carla Menezes", "carla@lumen.local", unidade.getId()));

        assertEquals("Temp#1234", resp.senhaTemporaria());
        assertEquals("U.03 Boa Viagem", resp.gestor().unidade().nome());

        ArgumentCaptor<Usuario> captor = ArgumentCaptor.forClass(Usuario.class);
        verify(usuarioRepository).save(captor.capture());
        assertEquals(PerfilUsuario.GESTOR_UNIDADE, captor.getValue().getPerfil());
        assertEquals(StatusConta.ATIVA, captor.getValue().getStatusConta());
        assertTrue(captor.getValue().isAtivo());
    }

    @Test
    void deveRecusarEmailDuplicadoEDesativarSomenteGestor() {
        when(usuarioService.normalizarEmail("dup@lumen.local")).thenReturn("dup@lumen.local");
        when(usuarioRepository.existsByEmail("dup@lumen.local")).thenReturn(true);

        assertThrows(ConflitoException.class, () ->
            service.cadastrar(new GestorUnidadeRequest("Carla", "dup@lumen.local", unidade.getId())));

        Usuario analista = new Usuario();
        analista.setId(UUID.randomUUID());
        analista.setPerfil(PerfilUsuario.ANALISTA_SUPORTE);
        when(usuarioRepository.findById(analista.getId())).thenReturn(Optional.of(analista));

        assertThrows(RecursoNaoEncontradoException.class, () -> service.desativar(analista.getId()));

        Usuario gestor = new Usuario();
        gestor.setId(UUID.randomUUID());
        gestor.setPerfil(PerfilUsuario.GESTOR_UNIDADE);
        gestor.setAtivo(true);
        gestor.setUnidade(unidade);
        when(usuarioRepository.findById(gestor.getId())).thenReturn(Optional.of(gestor));

        assertFalse(service.desativar(gestor.getId()).ativo());
    }
}
