const test = require("node:test");
const assert = require("node:assert/strict");
const {handoffMatches, handoffSection} = require("../../main/webapp/assets/js/care-exam-plan.js");

const draft = text => handoffMatches([["Nhu cầu tiếp nhận", text]]).map(handoffSection).join("\n");

test("eight intake profiles yield distinct drafts with relevant details", () => {
    const cases = [
        ["Cần ghi chú dị ứng thực phẩm. Ưu tiên sinh hoạt ngắn.", "sinh hoạt ngắn"],
        ["Cần hỗ trợ chuẩn bị đồ dùng cá nhân. Thích nghe đài vào buổi chiều.", "nghe đài vào buổi chiều"],
        ["Cần hỗ trợ đi từ phòng đến nhà ăn. Quen đọc báo sau bữa sáng.", "đọc báo sau bữa sáng"],
        ["Cần hỗ trợ sắp xếp thời gian sinh hoạt. Thích chăm cây và nghe nhạc.", "chăm cây, nghe nhạc"],
        ["Cần hỗ trợ sắp xếp vật dụng và làm quen đường đi ở khu lưu trú.", "Di chuyển trong khu lưu trú"],
        ["Ưu tiên hướng dẫn chữ lớn và giữ cách bố trí vật dụng nhất quán.", "lịch chữ lớn"],
        ["Ưu tiên phòng yên tĩnh và hỗ trợ làm quen lịch sinh hoạt trong tuần đầu.", "trong tuần đầu"],
        ["Ưu tiên trao đổi trực diện. Thích tham gia sinh hoạt nhóm nhỏ.", "Trao đổi trực diện"]
    ];
    const outputs = cases.map(([text, term]) => {
        const result = draft("Hồ sơ giả lập. " + text);
        assert.ok(result.includes(term), term);
        return result;
    });
    assert.equal(new Set(outputs).size, 8);
});

test("missing, negated and family-only history do not populate a draft", () => {
    assert.equal(draft(null), "");
    assert.equal(draft("Chưa ghi nhận. Không cần hỗ trợ đi lại. Tiền sử gia đình: tăng huyết áp."), "");
    assert.equal(draft("Thích ăn tôm."), "");
});

test("combine exam and intake evidence once per topic and preserve source", () => {
    const matches = handoffMatches([
        ["Dị ứng", "Penicillin và hải sản"],
        ["Nhu cầu tiếp nhận", "Theo dõi huyết áp sáng tối, nhắc uống thuốc đúng giờ."],
        ["Chẩn đoán", "Tăng huyết áp, giảm trí nhớ"],
        ["Triệu chứng", "Khó ngủ"]
    ]);
    assert.deepEqual(matches.map(m => m.rule[0]), ["Đối chiếu dị ứng thực phẩm", "Nhắc lịch dùng thuốc",
        "Theo dõi huyết áp", "Lịch sinh hoạt", "Không gian nghỉ ngơi"]);
    assert.match(handoffSection(matches[2]), /sáng tối/);
    assert.equal(matches[3].source, "Chẩn đoán");
    assert.equal(matches[4].source, "Triệu chứng");
});

test("free text and drug details are not copied to handoff", () => {
    const result = draft("Thích nghe đài, ghi chú riêng. Thuốc đang dùng: Losartan 50mg.");
    assert.match(result, /nghe đài/);
    assert.doesNotMatch(result, /ghi chú riêng|Losartan|50mg/);
});
