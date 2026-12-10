package com.agendagamer.api.config;

import com.agendagamer.api.web.PageSessionService;
import com.agendagamer.api.config.SessionStore.User;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Redireciona visitantes sem sessão para o login antes de renderizar páginas protegidas. */
@Configuration
public class PageAuthenticationConfig implements WebMvcConfigurer {
  private final PageSessionService sessions;

  public PageAuthenticationConfig(PageSessionService sessions) {
    this.sessions = sessions;
  }

  @Override
  public void addInterceptors(InterceptorRegistry registry) {
    registry.addInterceptor(new HandlerInterceptor() {
      @Override
      public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
          throws Exception {
        if (!(handler instanceof HandlerMethod method)) return true;
        String packageName = method.getBeanType().getPackageName();
        // Protege somente as páginas MVC Thymeleaf. Os controllers REST mantêm suas regras próprias.
        if (!"com.agendagamer.api.web".equals(packageName)) return true;

        String path = request.getServletPath();
        if (isPublicAuthenticationPage(path)) return true;
        User user = sessions.current(request.getSession(false));
        if (user == null) {
          response.sendRedirect(request.getContextPath() + "/login");
          return false;
        }
        // E-mail pendente não impede a navegação e a consulta da plataforma.
        // As ações sociais de escrita são bloqueadas centralmente no GameService.
        return true;
      }
    }).addPathPatterns("/**")
      .excludePathPatterns("/assets/**", "/css/**", "/js/**", "/webjars/**", "/uploads/**", "/favicon.ico");
  }

  private static boolean isPublicAuthenticationPage(String path) {
    return "/".equals(path)
        || "/login".equals(path)
        || "/cadastro".equals(path)
        || "/verificar-email".equals(path)
        || "/recuperar-senha".equals(path)
        // O pedido de token e a redefinição precisam funcionar sem sessão autenticada.
        || "/recuperar-senha/email".equals(path)
        || "/recuperar-senha/token".equals(path);
  }
}
