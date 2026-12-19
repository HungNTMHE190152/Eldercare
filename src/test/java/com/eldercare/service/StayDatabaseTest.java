package com.eldercare.service;

import com.eldercare.constants.CenterTime;
import com.eldercare.dto.*;
import com.eldercare.model.*;
import com.eldercare.repository.ResidentRepository;
import com.eldercare.utils.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.math.BigDecimal;
import java.sql.Connection;
import java.time.LocalDate;
import java.util.*;
import static com.eldercare.utils.Jdbc.*;
import static org.junit.jupiter.api.Assertions.*;

/** Uses synthetic data and commits several transactions. Only run on a disposable, migrated DB. */
@EnabledIfEnvironmentVariable(named="ELDERCARE_DB_NAME",matches="ElderCare_Test_[A-Za-z0-9_]+")
class StayDatabaseTest {
    private final AdmissionService admissions=new AdmissionService();
    private final AdmissionPaymentService payments=new AdmissionPaymentService();
    private final StayLedger ledger=new StayLedger();
    private final ResidentRepository residents=new ResidentRepository();
    private final LocalDate today=LocalDate.now(CenterTime.ZONE);

    private Account create(Connection c,Role role,String position) throws Exception {
        int id=insert(c,"""
                INSERT INTO Users(RoleID,FullName,Email,PasswordHash,Position) OUTPUT inserted.UserID
                SELECT RoleID,?,?,?,? FROM Roles WHERE UPPER(RoleName)=?
                ""","Test "+role,UUID.randomUUID()+"@example.invalid","unused",position,role.name());
        return new Account(id,"Test",role,position);
    }

    private void step(Account a,int id,String action,Integer bed,Integer type) throws Exception {
        admissions.advance(a,id,new AdmissionChange(action,"Kiểm thử",bed,null,null,type));
    }

    private int pendingOffer(Connection c,int id) throws Exception {
        return (int)one(c,"""
                SELECT RequestID AS id FROM dbo.AdmissionRequests WHERE OriginalRequestID=?
                AND RequestType='TRANSFER' AND Status='AWAITING_FAMILY'
                """,id).get("id");
    }

    private void decide(Account actor,int id,int transfer,String action) throws Exception {
        admissions.advance(actor,id,new AdmissionChange(action,null,null,null,null,null,transfer));
    }

    private SepayWebhookPayload payload(long code,int invoice,BigDecimal amount,SepayConfig config) {
        return new SepayWebhookPayload(code,"MB",null,"0123456789",null,config.paymentCode(invoice),
                "","in","",amount,null,"TEST",null);
    }

    @Test @SuppressWarnings("unchecked")
    void lifecycle() throws Exception {
        try (var c=Database.connect()) {
            assertTrue(c.getCatalog().startsWith("ElderCare_Test_"));
            var f=create(c,Role.FAMILY,null);
            var m=create(c,Role.MANAGER,null);
            var s=create(c,Role.STAFF,"Receptionist");
            var cashier=create(c,Role.STAFF,"Cashier");
            var beds=rows(c,"""
                    SELECT b.BedID AS id,r.RoomTypeID AS type,t.MonthlyPrice AS price FROM Beds b JOIN Rooms r ON b.RoomID=r.RoomID
                    JOIN RoomTypes t ON t.RoomTypeID=r.RoomTypeID WHERE b.Status='AVAILABLE' ORDER BY t.MonthlyPrice
                    """);
            var low=beds.getFirst();
            var high=beds.getLast();
            int first=(int)low.get("id"), second=(int)high.get("id"), type=(int)high.get("type");
            int id=admissions.create(f,new AdmissionEnrollment("Cư dân thử",String.format("%012d",f.id()),today.minusYears(75),
                    "Nam","Địa chỉ","Không","Không","Con","123456789000","Test",today,today.plusMonths(3),"Test",
                    (int)low.get("type"),null,Set.of(),"proof.pdf","health.pdf"));
            assertFalse(admissions.list(f).isEmpty());
            assertTrue(one(c,"SELECT h.ElderlyID FROM HealthRecords h JOIN AdmissionRequests a ON a.ElderlyID=h.ElderlyID WHERE a.RequestID=?",id).isEmpty());
            step(s,id,"verify",null,null);
            step(s,id,"reserve",first,null);
            update(c,"UPDATE ResidencyRecords SET ReservedUntil=DATEADD(hour,-1,GETDATE()) WHERE RequestID=?",id);
            assertThrows(IllegalStateException.class,()->step(s,id,"draft",null,null));
            StayLifecycle.runDue();
            assertEquals("APPROVED",admissions.detail(f,id).get("status"));
            step(s,id,"reserve",first,null);
            step(s,id,"draft",null,null);
            step(m,id,"approveContract",null,null);
            step(f,id,"confirm",null,null);
            byte[] original=ledger.signed(f,id);
            assertTrue(original.length>1000);
            assertEquals(today.plusMonths(1).toString(),payments.initialInvoice(c,id,false).get("ends").toString());
            payments.record(cashier,id,(BigDecimal)low.get("price"),"CASH","first-"+id);
            var initial=payments.initialInvoice(c,id,false);
            assertEquals(true,((List<Map<String,Object>>)ledger.detail(m,id).get("bills")).getFirst().get("partial"));
            payments.record(cashier,id,(BigDecimal)initial.get("balance"),"CASH","rest-"+id);
            step(s,id,"checkIn",null,null);
            var overview = residents.detail(f,id);
            assertEquals(low.get("price"),overview.get("roomFee"));
            assertEquals(75L,overview.get("age"));
            assertNotNull(overview.get("checkedIn"));
            assertEquals(1,((List<?>)overview.get("history")).size());
            assertEquals("Test FAMILY",overview.get("familyName"));
            assertEquals(0,((BigDecimal)overview.get("balance")).signum());
            assertThrows(SecurityException.class,()->residents.detail(cashier,id));
            assertFalse(admissions.transferOptions(s,id,type).isEmpty());
            assertThrows(SecurityException.class,()->admissions.transferOptions(f,id,type));
            assertThrows(SecurityException.class,()->residents.create(f,id,new ResidentRequest("TRANSFER","test",null,type)));
            step(f,id,"requestTransfer",null,type);
            admissions.transferWorkspace(s);
            step(s,id,"proposeTransferBed",second,null);
            admissions.transferWorkspace(m);
            assertThrows(IllegalArgumentException.class,()->step(m,id,"approveTransfer",first,null));
            step(m,id,"approveTransfer",null,null);
            var config=new SepayConfig("sandbox","demo","test","http://localhost","MB","0123456789","DEMO","EC",
                    "compact","https://qr.sepay.vn/img","","","","",300);
            int declined=pendingOffer(c,id);
            assertThrows(SecurityException.class,()->decide(s,id,declined,"acceptTransfer"));
            assertThrows(SecurityException.class,()->decide(m,id,declined,"acceptTransfer"));
            var other=create(c,Role.FAMILY,null);
            assertThrows(NoSuchElementException.class,()->residents.detail(other,id));
            assertThrows(NoSuchElementException.class,()->decide(other,id,declined,"acceptTransfer"));
            assertThrows(NoSuchElementException.class,()->payments.familySepayDetail(f,id,config));
            assertThrows(IllegalStateException.class,()->payments.record(cashier,id,BigDecimal.TEN,"CASH","early-"+id));
            assertEquals("RESERVED",one(c,"SELECT Status AS st FROM Beds WHERE BedID=?",second).get("st"));
            assertEquals(first,residents.detail(f,id).get("bedId"));
            decide(f,id,declined,"declineTransfer");
            assertEquals("AVAILABLE",one(c,"SELECT Status AS st FROM Beds WHERE BedID=?",second).get("st"));
            step(s,id,"requestTransfer",second,type);
            step(m,id,"approveTransfer",null,null);
            int expired=pendingOffer(c,id);
            update(c,"UPDATE TransferOffers SET HoldUntil=DATEADD(hour,-1,GETDATE()) WHERE TransferID=?",expired);
            assertThrows(IllegalStateException.class,()->decide(f,id,expired,"acceptTransfer"));
            StayLifecycle.runDue();
            assertEquals("AVAILABLE",one(c,"SELECT Status AS st FROM Beds WHERE BedID=?",second).get("st"));
            assertEquals(first,residents.detail(f,id).get("bedId"));
            step(s,id,"requestTransfer",second,type);
            step(m,id,"approveTransfer",null,null);
            int upgrade=pendingOffer(c,id);
            assertThrows(IllegalStateException.class,()->decide(f,id,declined,"acceptTransfer"));
            var offer=((List<Map<String,Object>>)admissions.transferWorkspace(f).get("transfers")).getFirst();
            assertEquals(upgrade,offer.get("id"));
            var quote=(BigDecimal)offer.get("offerTotal");
            assertTrue(quote.signum()>0);
            assertEquals(1,((List<?>)ledger.detail(f,id).get("bills")).size());
            assertTrue(((List<?>)ledger.detail(f,id).get("annexes")).isEmpty());
            update(c,"UPDATE RoomTypes SET MonthlyPrice=MonthlyPrice+1000 WHERE RoomTypeID=?",type);
            decide(f,id,upgrade,"acceptTransfer");
            assertThrows(IllegalStateException.class,()->decide(f,id,upgrade,"acceptTransfer"));
            assertEquals(2,((List<?>)ledger.detail(f,id).get("bills")).size());
            assertEquals(first,residents.detail(f,id).get("bedId"));
            assertTrue(admissions.hasTransferInStatus(id,"AWAITING_PAYMENT"));
            var inv=((List<Map<String,Object>>)ledger.detail(f,id).get("bills")).getFirst();
            assertEquals("TRANSFER",inv.get("kind"));
            assertEquals(0,quote.compareTo((BigDecimal)inv.get("total")));
            int invoice=(int)inv.get("invoiceId");
            assertEquals(quote, residents.detail(m,id).get("balance"));
            var publicRows=(List<Map<String,Object>>)admissions.transferWorkspace(f).get("transfers");
            assertTrue(((List<?>)publicRows.getFirst().get("proposedRoomOccupants")).isEmpty());
            var paid=payload(100000L+id,invoice,((BigDecimal)inv.get("total")).add(BigDecimal.TEN),config);
            assertTrue(payments.reconcileSepay(paid,"",config).paid());
            assertEquals(SepaySyncResult.Outcome.ALREADY_PROCESSED,payments.reconcileSepay(paid,"",config).outcome());
            assertEquals(second,residents.detail(f,id).get("bedId"));
            assertEquals(high.get("price"),one(c,"SELECT RoomFee AS fee FROM Contracts WHERE RequestID=?",id).get("fee"));
            assertThrows(SecurityException.class,()->ledger.post(f,id,invoice,"approveRefund","test",null,""));
            ledger.post(m,id,invoice,"approveRefund","Dư tiền",null,"");
            ledger.post(cashier,id,invoice,"paidRefund","R-"+id,null,"");
            assertThrows(IllegalStateException.class,()->ledger.post(cashier,id,invoice,"paidRefund","R-"+id,null,""));
            assertTrue(ledger.pdf(f,id,invoice).length>1000);
            assertFalse(ledger.list(m).isEmpty());
            assertThrows(NoSuchElementException.class,()->ledger.detail(create(c,Role.FAMILY,null),id));
            int lowType=(int)low.get("type");
            assertTrue(admissions.transferOptions(s,id,lowType).isEmpty());
            assertThrows(IllegalStateException.class,()->step(f,id,"requestTransfer",null,lowType));
            assertThrows(IllegalStateException.class,()->step(s,id,"requestTransfer",first,lowType));
            assertThrows(IllegalStateException.class,()->step(m,id,"requestTransfer",first,lowType));
            assertEquals("AVAILABLE",one(c,"SELECT Status AS st FROM Beds WHERE BedID=?",first).get("st"));

            // Match the signed rate, not the higher catalog price of the occupied room.
            String setPrice="UPDATE RoomTypes SET MonthlyPrice=? WHERE RoomTypeID=?";
            update(c,setPrice,high.get("price"),lowType);
            step(f,id,"requestTransfer",null,lowType);
            update(c,setPrice,low.get("price"),lowType);
            assertThrows(IllegalStateException.class,()->step(s,id,"proposeTransferBed",first,null));
            update(c,setPrice,high.get("price"),lowType);
            step(s,id,"proposeTransferBed",first,null);
            update(c,setPrice,low.get("price"),lowType);
            assertThrows(IllegalStateException.class,()->step(m,id,"approveTransfer",null,null));
            assertEquals("AVAILABLE",one(c,"SELECT Status AS st FROM Beds WHERE BedID=?",first).get("st"));
            update(c,setPrice,high.get("price"),lowType);
            step(m,id,"approveTransfer",null,null);
            int samePrice=pendingOffer(c,id);
            // Simulate an old lower-priced offer. Refuse acceptance, keep the current stay intact.
            String setOffer="UPDATE AdmissionRequests SET ApprovedRoomFee=? WHERE RequestID=?";
            update(c,setOffer,low.get("price"),samePrice);
            assertThrows(IllegalStateException.class,()->decide(f,id,samePrice,"acceptTransfer"));
            update(c,setOffer,high.get("price"),samePrice);
            assertEquals(second,residents.detail(f,id).get("bedId"));
            var free=((List<Map<String,Object>>)admissions.transferWorkspace(f).get("transfers")).getFirst();
            assertEquals(0,((BigDecimal)free.get("offerTotal")).signum());
            decide(f,id,samePrice,"acceptTransfer");
            assertEquals(first,residents.detail(f,id).get("bedId"));
            assertEquals(2,((List<?>)ledger.detail(f,id).get("bills")).size());
            var annexes=(List<Map<String,Object>>)ledger.detail(f,id).get("annexes");
            assertEquals(2,annexes.size());
            assertTrue(annexes.stream().allMatch(x->x.get("acceptedAt")!=null && x.get("acceptedBy")!=null));
            step(s,id,"requestTransfer",second,type);
            step(m,id,"approveTransfer",null,null);
            decide(f,id,pendingOffer(c,id),"acceptTransfer");
            var late=((List<Map<String,Object>>)ledger.detail(f,id).get("bills")).getFirst();
            int lateId=(int)late.get("invoiceId");
            update(c,"UPDATE Invoices SET HoldUntil=DATEADD(day,-1,GETDATE()) WHERE InvoiceID=?",lateId);
            var latePayment=payload(200000L+id,lateId,(BigDecimal)late.get("total"),config);
            payments.reconcileSepay(latePayment,"",config);
            assertEquals("CANCELLED",one(c,"SELECT Status AS st FROM Invoices WHERE InvoiceID=?",lateId).get("st"));
            assertEquals(first,residents.detail(f,id).get("bedId"));
            assertEquals("AVAILABLE",one(c,"SELECT Status AS st FROM Beds WHERE BedID=?",second).get("st"));
            ledger.post(m,id,lateId,"approveRefund","Thanh toán muộn",null,"");
            ledger.post(cashier,id,lateId,"paidRefund","late-"+id,null,"");
            step(s,id,"requestTransfer",second,type);
            step(m,id,"approveTransfer",null,null);
            decide(f,id,pendingOffer(c,id),"acceptTransfer");
            var partial=((List<Map<String,Object>>)ledger.detail(f,id).get("bills")).getFirst();
            int partialId=(int)partial.get("invoiceId");
            payments.record(cashier,id,BigDecimal.TEN,"CASH","partial-"+id);
            ledger.post(m,id,partialId,"closePartial","Hủy nâng hạng",null,"");
            ledger.post(cashier,id,partialId,"paidRefund","refund-"+id,null,"");
            assertEquals(first,residents.detail(f,id).get("bedId"));
            int peer=(int)beds.stream().filter(b->low.get("type").equals(b.get("type")) && !low.get("id").equals(b.get("id")))
                    .findFirst().orElseThrow().get("id");
            step(s,id,"requestTransfer",peer,(int)low.get("type"));
            step(m,id,"approveTransfer",null,null);
            int equal=pendingOffer(c,id);
            assertEquals(first,residents.detail(f,id).get("bedId"));
            decide(f,id,equal,"acceptTransfer");
            assertEquals(peer,residents.detail(f,id).get("bedId"));
            assertEquals("AVAILABLE",one(c,"SELECT Status AS st FROM Beds WHERE BedID=?",first).get("st"));
            assertTrue(one(c,"SELECT InvoiceID FROM Invoices WHERE TransferRequestID=?",equal).isEmpty());
            update(c,setPrice,low.get("price"),lowType);
            update(c,setPrice,high.get("price"),type);
            int ext=residents.create(f,id,new ResidentRequest("EXTENSION","test",today.plusMonths(4),null));
            residents.review(m,ext,true,"test");
            residents.complete(s,ext,null,"test",true);
            assertArrayEquals(original,ledger.signed(f,id));
            assertEquals(today.plusMonths(4).toString(),admissions.detail(f,id).get("ends").toString());
            assertEquals(4,((List<?>)ledger.detail(m,id).get("annexes")).size());
            verifyCalendarBilling(c,id);
            StayLifecycle.runDue(today.plusMonths(1).minusDays(1).atStartOfDay());
            assertTrue(((List<Map<String,Object>>)ledger.detail(cashier,id).get("bills")).stream()
                    .noneMatch(i -> "MONTHLY".equals(i.get("kind"))));
            StayLifecycle.runDue(today.plusMonths(1).atStartOfDay());
            StayLifecycle.runDue(today.plusMonths(1).atStartOfDay());
            var history=(List<Map<String,Object>>) ledger.detail(cashier,id).get("bills");
            assertEquals(1,history.stream().filter(i->"MONTHLY".equals(i.get("kind"))).count());
            var monthly=history.getFirst();
            assertEquals(today.plusMonths(1).toString(),monthly.get("starts").toString());
            assertEquals(today.plusMonths(2).toString(),monthly.get("ends").toString());
            int dis=residents.create(f,id,new ResidentRequest("DISCHARGE","test",null,null));
            residents.review(m,dis,true,"test");
            assertThrows(IllegalStateException.class,()->residents.complete(s,dis,null,"test",true));
            int monthlyId=(int)monthly.get("invoiceId");
            ledger.post(cashier,id,monthlyId,"collect","M-"+id,BigDecimal.TEN,"CASH");
            assertTrue(payments.reconcileSepay(payload(300000L+id,monthlyId,
                    ((BigDecimal)monthly.get("balance")).subtract(BigDecimal.TEN),config),"",config).paid());
            assertTrue(ledger.pdf(f,id,monthlyId).length>1000);
            assertEquals(peer,residents.detail(f,id).get("bedId"));
            residents.complete(s,dis,null,"test",true);
            var ended = residents.detail(f,id);
            assertEquals("COMPLETED",ended.get("stayStatus"));
            assertNotNull(ended.get("checkedOut"));
            assertEquals(0,((BigDecimal)ended.get("balance")).signum());
            assertEquals(4,((List<?>)ended.get("history")).size());
            assertEquals("AVAILABLE",one(c,"SELECT Status AS st FROM Beds WHERE BedID=?",peer).get("st"));
        }
    }

    // Exercise a full contract and two short extensions without leaving invoices in the main fixture.
    private void verifyCalendarBilling(Connection c,int id) throws Exception {
        c.setAutoCommit(false);
        try {
            var start = LocalDate.of(2026,12,1);
            var end = start.plusYears(1);
            var contract = one(c,"SELECT ContractID AS id FROM Contracts WHERE RequestID=? AND Status='CONFIRMED'",id).get("id");
            update(c,"UPDATE Contracts SET StartDate=?, EndDate=?, RoomFee=3100000, CareFee=310000 WHERE ContractID=?",start,end,contract);
            update(c,"UPDATE Invoices SET PeriodStart=?,PeriodEnd=? WHERE ContractID=? AND InvoiceKind='INITIAL'",start,start.plusMonths(1),contract);
            String query="SELECT PeriodStart AS s,PeriodEnd AS e,RoomFee AS room,CareFee AS care,AdditionalFee AS vat FROM Invoices WHERE ContractID=? AND InvoiceKind='MONTHLY' ORDER BY PeriodStart";
            StayLifecycle.billCycles(c,id,start.plusDays(30));
            assertTrue(rows(c,query,contract).isEmpty());
            StayLifecycle.billCycles(c,id,end);
            StayLifecycle.billCycles(c,id,end);
            var annual=rows(c,query,contract);
            assertEquals(11,annual.size());
            for (int i=0; i<11; i++) {
                assertEquals(start.plusMonths(i+1).toString(),annual.get(i).get("s").toString());
                assertEquals(start.plusMonths(i+2).toString(),annual.get(i).get("e").toString());
            }
            update(c,"UPDATE Contracts SET EndDate=? WHERE ContractID=?",end.plusDays(5),contract);
            StayLifecycle.billCycles(c,id,end);
            var last=rows(c,query,contract).getLast();
            assertEquals(500000,((BigDecimal)last.get("room")).intValueExact());
            assertEquals(50000,((BigDecimal)last.get("care")).intValueExact());
            assertEquals(55000,((BigDecimal)last.get("vat")).intValueExact());
            update(c,"UPDATE Contracts SET EndDate=? WHERE ContractID=?",end.plusDays(7),contract);
            StayLifecycle.billCycles(c,id,end.plusDays(5));
            var extra=rows(c,query,contract).getLast();
            assertEquals(end.plusDays(5).toString(),extra.get("s").toString());
            assertEquals(200000,((BigDecimal)extra.get("room")).intValueExact());
        } finally {
            c.rollback();
            c.setAutoCommit(true);
        }
    }
}
