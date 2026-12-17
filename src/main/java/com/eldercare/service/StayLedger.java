package com.eldercare.service;

import com.eldercare.constants.Constants;
import com.eldercare.model.Account;
import com.eldercare.model.Role;
import com.eldercare.repository.AdmissionRepository;
import com.eldercare.repository.AdmissionPaymentRepository;
import com.eldercare.utils.Database;
import com.eldercare.utils.Jdbc;
import com.eldercare.utils.SepayConfig;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.*;

import static com.eldercare.utils.Jdbc.*;

/** Invoice history is scoped to a dossier, including cancelled contracts and late receipts. */
public final class StayLedger {
    private static final String INVOICES = """
            SELECT i.InvoiceID AS invoiceId,i.InvoiceCode AS code,i.InvoiceKind AS kind,i.Status AS invoiceStatus,
                   i.PeriodStart AS starts,i.PeriodEnd AS ends,i.DueDate AS due,i.CreatedAt AS issued,
                   i.RoomFee AS roomFee,i.CareFee AS careFee,i.AdditionalFee AS vatFee,i.TotalAmount AS total,
                   ct.ContractCode AS contractCode,ct.Status AS contractStatus,ct.RequestID AS root,
                   i.TransferRequestID AS transferId,COALESCE(p.received,0) AS verified,p.lastPaid AS lastVerified,
                   COALESCE(ref.refunded,0) AS refunded,ref.pending AS pending,ref.waiting AS waiting
            FROM dbo.Invoices i JOIN dbo.Contracts ct ON ct.ContractID=i.ContractID
            OUTER APPLY (SELECT SUM(Amount) AS received, MAX(VerifiedAt) AS lastPaid FROM dbo.Payments
                WHERE InvoiceID=i.InvoiceID AND Status='SUCCESS' AND VerifiedAt IS NOT NULL) p
            OUTER APPLY (SELECT SUM(CASE WHEN PaidAt IS NOT NULL THEN Amount ELSE 0 END) AS refunded,
                MAX(CASE WHEN PaidAt IS NULL THEN RefundID END) AS pending,
                SUM(CASE WHEN PaidAt IS NULL THEN Amount ELSE 0 END) AS waiting
                FROM dbo.StayRefund WHERE InvoiceID=i.InvoiceID) ref
            WHERE ct.RequestID=?
            """;

    static BigDecimal refundable(BigDecimal received, BigDecimal refunded, BigDecimal total, boolean voided) {
        return received.subtract(refunded).subtract(voided ? BigDecimal.ZERO : total).max(BigDecimal.ZERO);
    }

    private static void amounts(Map<String,Object> invoice) {
        BigDecimal received=(BigDecimal)invoice.get("verified");
        BigDecimal total=(BigDecimal)invoice.get("total");
        BigDecimal returned=(BigDecimal)invoice.get("refunded");
        BigDecimal net=received.subtract(returned);
        boolean cancelled="CANCELLED".equals(invoice.get("invoiceStatus"));
        boolean partial=!cancelled && net.signum()>0 && net.compareTo(total)<0;
        boolean collectible=!cancelled && "CONFIRMED".equals(invoice.get("contractStatus"))
                && Set.of("UNPAID","OVERDUE").contains(invoice.get("invoiceStatus"));
        invoice.put("balance",cancelled ? BigDecimal.ZERO : total.subtract(net).max(BigDecimal.ZERO));
        invoice.put("refundable",refundable(received,returned,total,cancelled));
        invoice.put("partial",partial);
        invoice.put("canClose",partial && collectible && !"MONTHLY".equals(invoice.get("kind")));
        invoice.put("collectible",collectible);
        invoice.put("paid",!cancelled && net.compareTo(total)>=0);
    }

    private static void authorize(Account actor,Map<String,Object> row) {
        if (!actor.isAdmissionsViewer() && !actor.isCashier()) throw new SecurityException();
        if (row.isEmpty()
                || actor.role()==Role.FAMILY && !Objects.equals(actor.id(),row.get("familyId"))
                || actor.role()==Role.ELDERLY && !Objects.equals(actor.id(),row.get("elderlyUserId"))
                || actor.role()==Role.MANAGER && Constants.UNVERIFIED_ADMISSIONS.contains(row.get("status"))
                || actor.isCashier() && !Boolean.TRUE.equals(row.get("hasInvoice"))) throw new NoSuchElementException();
    }

    private static Map<String,Object> dossier(Connection c,Account actor,int root,boolean lock) throws SQLException {
        var row=new AdmissionRepository().findRequest(c,root,lock);
        if (actor.isCashier() && !row.isEmpty()) {
            row.put("hasInvoice",!one(c,"SELECT TOP 1 InvoiceID FROM dbo.Invoices i JOIN dbo.Contracts ct ON ct.ContractID=i.ContractID WHERE ct.RequestID=?",root).isEmpty());
        }
        authorize(actor,row);
        return row;
    }

    public List<Map<String,Object>> list(Account actor) throws SQLException {
        if (!actor.isAdmissionsViewer() && !actor.isCashier()) throw new SecurityException();
        try (var c=Database.connect()) {
            return rows(c, """
                    SELECT a.RequestID AS id,e.FullName AS elderly,COUNT(*) AS bills,
                        SUM(CASE WHEN i.Status IN ('UNPAID','OVERDUE') AND i.TotalAmount>COALESCE(p.received,0)
                            THEN i.TotalAmount-COALESCE(p.received,0) ELSE 0 END) AS balance,
                        SUM(CASE WHEN COALESCE(p.received,0)-COALESCE(ref.sent,0)>
                            CASE WHEN i.Status='CANCELLED' THEN 0 ELSE i.TotalAmount END THEN 1 ELSE 0 END) AS review
                    FROM dbo.Invoices i JOIN dbo.Contracts ct ON i.ContractID=ct.ContractID
                    JOIN dbo.AdmissionRequests a ON a.RequestID=ct.RequestID JOIN dbo.ElderlyProfiles e ON a.ElderlyID=e.ElderlyID
                    OUTER APPLY (SELECT SUM(Amount) AS received FROM dbo.Payments WHERE InvoiceID=i.InvoiceID
                        AND Status='SUCCESS' AND VerifiedAt IS NOT NULL) p
                    OUTER APPLY (SELECT SUM(Amount) AS sent FROM dbo.StayRefund WHERE InvoiceID=i.InvoiceID AND PaidAt IS NOT NULL) ref
                    WHERE a.RequestType='ADMISSION' AND (?=0 OR a.FamilyUserID=?) AND (?=0 OR e.UserID=?)
                    AND (?=0 OR a.Status NOT IN ('PENDING','NEEDS_DOCUMENTS'))
                    GROUP BY a.RequestID,e.FullName ORDER BY review DESC,balance DESC,id DESC
                    """,actor.role()==Role.FAMILY?1:0,actor.id(),actor.role()==Role.ELDERLY?1:0,actor.id(),actor.role()==Role.MANAGER?1:0);
        }
    }

    public Map<String,Object> detail(Account actor,int root) throws SQLException {
        try (var c=Database.connect()) {
            var row=dossier(c,actor,root,false);
            row.put("elderly",new AdmissionRepository().elderlyName(c,row.get("elderlyId")));
            var invoices=rows(c,INVOICES+" ORDER BY i.InvoiceID DESC",root);
            for (var i:invoices) {
                amounts(i);
                if ("MONTHLY".equals(i.get("kind")) && (actor.role()==Role.FAMILY || actor.role()==Role.ELDERLY)) {
                    AdmissionPaymentService.enrichSepay(i, SepayConfig.fromEnvironment());
                }
            }
            row.put("bills",invoices);
            row.put("receipts",rows(c, """
                    SELECT i.InvoiceID AS id,p.Amount AS amount,p.TransactionCode AS code,p.VerifiedAt AS stamp
                    FROM dbo.Payments p JOIN dbo.Invoices i ON i.InvoiceID=p.InvoiceID JOIN dbo.Contracts ct ON ct.ContractID=i.ContractID
                    WHERE ct.RequestID=? AND p.Status='SUCCESS' AND p.VerifiedAt IS NOT NULL ORDER BY p.PaymentID DESC
                    """,root));
            row.put("refunds",rows(c, """
                    SELECT i.InvoiceID AS id,r.Amount AS amount,r.Reference AS code,r.ApprovedAt AS approved,r.PaidAt AS stamp
                    FROM dbo.StayRefund r JOIN dbo.Invoices i ON i.InvoiceID=r.InvoiceID JOIN dbo.Contracts ct ON ct.ContractID=i.ContractID
                    WHERE ct.RequestID=? ORDER BY r.RefundID DESC
                    """,root));
            row.put("annexes",rows(c, """
                    SELECT x.ChangeID AS id,x.Kind AS kind,x.EffectiveAt AS stamp,x.OldLocation AS oldLocation,x.NewLocation AS newLocation,
                        x.OldFee AS oldFee,x.NewFee AS newFee,x.OldEnd AS oldEnd,x.NewEnd AS newEnd,u.FullName AS reviewer,
                        o.AcceptedAt AS acceptedAt,f.FullName AS acceptedBy,
                        i.InvoiceID AS invoiceId,i.TotalAmount AS difference,ct.ContractCode AS contractCode
                    FROM dbo.StayAnnex x JOIN dbo.Contracts ct ON x.ContractID=ct.ContractID JOIN dbo.Users u ON u.UserID=x.ApprovedBy
                    LEFT JOIN dbo.TransferOffers o ON o.TransferID=x.ChangeID
                    LEFT JOIN dbo.Users f ON f.UserID=o.AcceptedBy
                    LEFT JOIN dbo.Invoices i ON i.InvoiceID=x.InvoiceID WHERE ct.RequestID=? ORDER BY x.EffectiveAt DESC
                    """,root));
            if (actor.role()==Role.MANAGER || actor.isCashier() || actor.role()==Role.STAFF && actor.isAdmissionsOperator()) {
                row.put("events",rows(c, """
                        SELECT e.OccurredAt AS stamp,e.ActionName AS action,e.Detail AS detail,u.FullName AS actor
                        FROM dbo.StayAudit e LEFT JOIN dbo.Users u ON u.UserID=e.ActorID WHERE e.RequestID=? ORDER BY e.EventID DESC
                        """,root));
            }
            return row;
        }
    }

    public byte[] signed(Account actor,int root) throws SQLException {
        try (var c=Database.connect()) {
            dossier(c,actor,root,false);
            return (byte[])one(c,"SELECT TOP 1 SignedPdf AS pdf FROM dbo.Contracts WHERE RequestID=? AND Status IN ('CONFIRMED','ENDED','COMPLETED') ORDER BY ContractID DESC",root).get("pdf");
        }
    }

    public byte[] pdf(Account actor,int root,int invoice) throws SQLException,java.io.IOException {
        try (var c=Database.connect()) {
            var r=dossier(c,actor,root,false);
            var bill=one(c,INVOICES+" AND i.InvoiceID=?",root,invoice);
            if (bill.isEmpty() || "CANCELLED".equals(bill.get("invoiceStatus"))) throw new NoSuchElementException();
            amounts(bill);
            var entry=new AdmissionRepository().details(c,root);
            entry.putAll(r);
            entry.put("contractShortCode",bill.get("contractCode"));
            entry.put("startsVi",AdmissionService.formatDateVi(bill.get("starts")));
            entry.put("endsVi",AdmissionService.formatDateVi(bill.get("ends")));
            entry.put("roomTypeVi","Theo hóa đơn đã phát hành");
            return com.eldercare.utils.AdmissionPdfDocuments.invoicePdf(entry,bill,
                    new AdmissionPaymentRepository().verifiedPayments(c,invoice));
        }
    }

    /** Manager approves a credit. Cashier records the external payout with its own unique receipt. */
    public void post(Account actor,int root,int invoice,String action,String text,BigDecimal amount,String method) throws SQLException {
        if (text==null || text.isBlank() || text.length()>100) throw new IllegalArgumentException("Nhập lý do hoặc mã chứng từ hợp lệ.");
        Jdbc.transaction(c -> {
            var r=dossier(c,actor,root,true);
            var repo=new AdmissionPaymentRepository();
            if (one(c, """
                    SELECT i.InvoiceID FROM dbo.Invoices i WITH (UPDLOCK,HOLDLOCK)
                    JOIN dbo.Contracts ct ON ct.ContractID=i.ContractID WHERE i.InvoiceID=? AND ct.RequestID=?
                    """,invoice,root).isEmpty()) throw new NoSuchElementException();
            var i=one(c,INVOICES+" AND i.InvoiceID=?",root,invoice);
            if (i.isEmpty()) throw new NoSuchElementException();
            amounts(i);
            int family=(int)r.get("familyId");
            String notice;
            switch (action) {
                case "collect" -> {
                    if (!actor.isCashier()) throw new SecurityException();
                    var balance=(BigDecimal)i.get("balance");
                    if (!"MONTHLY".equals(i.get("kind")) || !Boolean.TRUE.equals(i.get("collectible"))
                            || !Constants.PAYMENT_METHODS.contains(method) || amount==null || amount.signum()<=0
                            || amount.compareTo(balance)>0 || amount.scale()>0) throw new IllegalArgumentException("Kiểm tra số tiền và phương thức thu.");
                    repo.insertVerifiedPayment(c,invoice,family,text,amount,method);
                    if (balance.compareTo(amount)==0) repo.updateInvoiceStatus(c,invoice,"PAID");
                    notice="Đã thu " + amount + " ₫";
                }
                case "approveRefund","closePartial" -> {
                    if (actor.role()!=Role.MANAGER) throw new SecurityException();
                    if (i.get("pending")!=null) throw new IllegalStateException("Khoản hoàn đang chờ thu ngân.");
                    BigDecimal credit=(BigDecimal)i.get("refundable");
                    if ("closePartial".equals(action)) {
                        if (!Boolean.TRUE.equals(i.get("canClose"))) throw new IllegalStateException("Không thể hủy hóa đơn này.");
                        if ("INITIAL".equals(i.get("kind")) && "CONFIRMED".equals(r.get("status"))) {
                            StayLifecycle.releaseInitial(c,root,family,"Hủy giữ chỗ để hoàn khoản đã thu.");
                        } else {
                            var tr=new AdmissionRepository().findOpenTransfer(c,root,true);
                            if (!"AWAITING_PAYMENT".equals(tr.get("status")) || !Objects.equals(i.get("transferId"),tr.get("id")))
                                throw new IllegalStateException("Yêu cầu không còn chờ thanh toán.");
                            StayLifecycle.releaseUpgrade(c,root,family,tr,"Hủy nâng hạng để hoàn khoản đã thu.");
                        }
                        credit=(BigDecimal)i.get("verified");
                    }
                    if (credit.signum()<=0) throw new IllegalStateException("Không có khoản cần hoàn.");
                    update(c,"INSERT INTO dbo.StayRefund(InvoiceID,Amount,Reason,ApprovedBy) VALUES(?,?,?,?)",invoice,credit,text,actor.id());
                    notice="Đã duyệt hoàn " + credit + " ₫";
                }
                case "paidRefund" -> {
                    if (!actor.isCashier()) throw new SecurityException();
                    if (i.get("pending")==null || ((BigDecimal)i.get("refundable")).compareTo((BigDecimal)i.get("waiting"))<0
                            || update(c,"UPDATE dbo.StayRefund SET PaidAt=SYSDATETIME(),PaidBy=?,Reference=? WHERE RefundID=? AND PaidAt IS NULL",
                            actor.id(),text,i.get("pending"))!=1) throw new IllegalStateException("Khoản hoàn không còn hợp lệ.");
                    notice="Đã hoàn " + i.get("waiting") + " ₫";
                }
                default -> throw new IllegalArgumentException("Thao tác không hợp lệ.");
            }
            StayLifecycle.audit(c,root,actor.id(),action,"#" + invoice + " · " + notice + " · " + text);
            repo.insertAdmissionNotification(c,family,notice,"Hồ sơ #" + root + " · hóa đơn #" + invoice);
            return null;
        });
    }
}
