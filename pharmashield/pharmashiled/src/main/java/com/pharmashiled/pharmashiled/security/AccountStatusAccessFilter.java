package com.pharmashiled.pharmashiled.security;
import com.pharmashiled.pharmashiled.enums.AccountStatus;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;
public class AccountStatusAccessFilter extends OncePerRequestFilter {
 @Override protected void doFilterInternal(HttpServletRequest req,HttpServletResponse res,FilterChain chain)throws ServletException,IOException{
  Authentication auth=SecurityContextHolder.getContext().getAuthentication();
  if(auth!=null&&auth.getPrincipal() instanceof AppUserDetails d&&d.getUser().getAccountStatus()!=AccountStatus.ACTIVE){String p=req.getRequestURI();boolean allowed=p.equals("/api/auth/me")||p.equals("/api/auth/logout")||p.equals("/api/auth/csrf");if(!allowed){res.setStatus(403);res.setContentType(MediaType.APPLICATION_JSON_VALUE+";charset=UTF-8");res.getWriter().write("{\"message\":\"Account verification is required before portal access.\"}");return;}}
  chain.doFilter(req,res);
 }
}
