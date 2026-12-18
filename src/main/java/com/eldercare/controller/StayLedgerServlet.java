package com.eldercare.controller;

import com.eldercare.constants.SessionKeys;
import com.eldercare.service.AccountService;
import com.eldercare.service.StayLedger;
import com.eldercare.utils.AdmissionPdfDocuments;
import com.eldercare.utils.Jdbc;
import com.eldercare.view.View;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.*;

import java.io.IOException;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.NoSuchElementException;
import java.util.Objects;

@WebServlet("/billing/*")
public final class StayLedgerServlet extends HttpServlet {
    private final StayLedger ledger=new StayLedger();

    @Override protected void doGet(HttpServletRequest req,HttpServletResponse resp) throws IOException,ServletException {
        handle(req,resp,false);
    }

    @Override protected void doPost(HttpServletRequest req,HttpServletResponse resp) throws IOException,ServletException {
        handle(req,resp,true);
    }

    private void handle(HttpServletRequest req,HttpServletResponse resp,boolean post) throws IOException,ServletException {
        req.setCharacterEncoding("UTF-8");
        resp.setHeader("Cache-Control","no-store");
        var session=req.getSession(false);
        if (session==null || !(session.getAttribute(SessionKeys.USER_ID) instanceof Integer user)) {
            View.redirect(req,resp,"/login");
            return;
        }
        try {
            var actor=new AccountService().findActive(user).orElseThrow(SecurityException::new);
            var csrf=session.getAttribute(SessionKeys.CSRF);
            req.setAttribute("account",actor);
            req.setAttribute("role",actor.role().name());
            req.setAttribute("csrf",csrf);
            String path=Objects.toString(req.getPathInfo(),"/");
            if ("/".equals(path) && !post) {
                req.setAttribute("dossiers",ledger.list(actor));
            } else if (path.matches("/[1-9][0-9]{0,8}(/[1-9][0-9]{0,8}[.]pdf)?")) {
                var parts=path.split("/");
                int id=Integer.parseInt(parts[1]);
                if (parts.length==3) {
                    if (post) throw new NoSuchElementException();
                    int invoice=Integer.parseInt(parts[2].split("[.]")[0]);
                    AdmissionPdfDocuments.writeHttpResponse(resp,ledger.pdf(actor,id,invoice),"hoa-don-"+invoice+".pdf",
                            req.getMethod(),"1".equals(req.getParameter("download")));
                    return;
                }
                if (post) {
                    if (csrf==null || !csrf.equals(req.getParameter("csrf"))) throw new SecurityException();
                    try {
                        if (!"yes".equals(req.getParameter("confirmed"))) throw new IllegalArgumentException("Cần xác nhận thao tác.");
                        String amount=req.getParameter("amount");
                        if (amount!=null && !amount.matches("[1-9][0-9]{0,11}")) throw new IllegalArgumentException("Nhập số tiền nguyên dương.");
                        ledger.post(actor,id,Integer.parseInt(req.getParameter("invoice")),
                                Objects.toString(req.getParameter("action"),""),Objects.toString(req.getParameter("reference"),"").strip(),
                                amount==null ? null : new BigDecimal(amount),Objects.toString(req.getParameter("method"),""));
                        session.setAttribute("ledgerFlash","Đã cập nhật hóa đơn và ghi nhật ký.");
                        View.redirect(req,resp,"/billing/"+id);
                        return;
                    } catch (IllegalStateException | IllegalArgumentException e) {
                        resp.setStatus(409);
                        req.setAttribute("error",e instanceof NumberFormatException ? "Mã hóa đơn không hợp lệ." : e.getMessage());
                    } catch (SQLException e) {
                        if (!Jdbc.isDuplicateKey(e)) throw e;
                        resp.setStatus(409);
                        req.setAttribute("error","Chứng từ đã được ghi nhận.");
                    }
                }
                req.setAttribute("notice",session.getAttribute("ledgerFlash"));
                session.removeAttribute("ledgerFlash");
                req.setAttribute("entry",ledger.detail(actor,id));
            } else throw new NoSuchElementException();
            View.display(req,resp,"stay-ledger");
        } catch (SecurityException e) {
            resp.sendError(403);
        } catch (NoSuchElementException e) {
            resp.sendError(404);
        } catch (SQLException e) {
            log("Stay ledger",e);
            resp.sendError(503);
        }
    }
}
