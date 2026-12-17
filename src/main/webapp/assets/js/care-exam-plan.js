// Only suggest handoff topics. Source excerpts stay on the doctor's screen.
const handoffRules = [
    ["Lịch sinh hoạt", /hay quên|trí nhớ|sa sút trí tuệ|nhắc lịch|thời gian sinh hoạt|làm quen lịch/,
        "Cư dân dễ nhận biết các mốc sinh hoạt trong ngày.",
        "Cùng cư dân sắp xếp lịch dễ xem và thống nhất cách nhắc trước hoạt động.",
        "Ghi hoạt động cần nhắc lại và cách nhắc phù hợp."],
    ["Hỗ trợ sinh hoạt nhẹ", /sinh hoạt nhẹ|hỗ trợ sinh hoạt|tự chăm sóc/,
        "Giữ những việc cư dân có thể tự thực hiện.",
        "Hỏi cư dân muốn tự làm phần nào trước khi hỗ trợ các việc hằng ngày.",
        "Ghi từng việc đã hỗ trợ và mức độ tự thực hiện."],
    ["Đường đi đến nhà ăn", /đi từ phòng đến nhà ăn|đi đến nhà ăn|đi tới nhà ăn/,
        "Cư dân quen đường từ phòng đến nhà ăn.",
        "Thống nhất điểm gặp và đồng hành đến nhà ăn theo nhu cầu trước bữa ăn.",
        "Ghi đoạn đường còn cần hướng dẫn và phản hồi sau mỗi lần đi."],
    ["Di chuyển trong khu lưu trú", /đường đi|đi lại|khó đi|đi đứng|di chuyển|từng bị ngã|té ngã|đau khớp gối|xe lăn/,
        "Xác định nơi cư dân muốn đến và mức hỗ trợ phù hợp.",
        "Cùng cư dân nhận diện lối đi và thống nhất lúc cần người đồng hành.",
        "Bàn giao những vị trí hoặc thời điểm cư dân gặp khó khăn."],
    ["Đồ dùng cá nhân", /đồ dùng cá nhân|sắp xếp vật dụng|bố trí vật dụng/,
        "Cư dân dễ tìm các vật dụng thường dùng.",
        "Cùng cư dân chọn vị trí dễ nhận biết, giữ cách sắp xếp nhất quán giữa các ca.",
        "Ghi những món còn khó tìm và vị trí đã thống nhất."],
    ["Hướng dẫn dễ đọc", /chữ lớn|chữ to|nhìn kém|thị lực giảm|mắt kém/,
        "Cư dân đọc được thông tin sinh hoạt.",
        "Chuẩn bị lịch chữ lớn và hỏi cư dân cỡ chữ nào dễ đọc.",
        "Bàn giao cách trình bày cư dân thấy rõ nhất."],
    ["Trao đổi trực diện", /trực diện|nghe kém|giảm thính lực|khó nghe/,
        "Cư dân tiếp nhận được thông tin khi trao đổi.",
        "Trao đổi trực diện, hỏi lại để xác nhận nội dung đã thống nhất.",
        "Ghi hình thức giao tiếp mà cư dân thấy thuận tiện."],
    ["Không gian nghỉ ngơi", /yên tĩnh|khó ngủ|mất ngủ|giấc ngủ/,
        "Tôn trọng giờ nghỉ và nhu cầu yên tĩnh của cư dân.",
        "Hỏi giờ nghỉ mong muốn và thống nhất cách hạn chế làm phiền.",
        "Ghi thời điểm giấc nghỉ bị gián đoạn và phản hồi của cư dân."],
    ["Vệ sinh cá nhân", /vệ sinh cá nhân|tắm rửa|thay quần áo|đánh răng/,
        "Giữ riêng tư khi vệ sinh cá nhân.",
        "Trao đổi trước về phần cư dân muốn tự làm và chuẩn bị đồ dùng theo thói quen.",
        "Ghi mức hỗ trợ cần thiết khi vệ sinh."],
    ["Hỗ trợ bữa ăn", /hỗ trợ ăn|hỗ trợ bữa|khó ăn|ăn uống|ăn kém|khó nhai|khó nuốt/,
        "Xác định nhu cầu hỗ trợ trong bữa ăn.",
        "Đối chiếu hướng dẫn ăn uống đã được xác nhận trước khi hỗ trợ.",
        "Ghi khó khăn trong bữa ăn và phản hồi của cư dân."],
    ["Đối chiếu dị ứng thực phẩm", /dị ứng thực phẩm|hải sản|tôm|đậu phộng|dị ứng sữa|dị ứng trứng/,
        "Thông tin dị ứng được bàn giao đến người chuẩn bị và phục vụ bữa ăn.",
        "Đối chiếu mục dị ứng trong hồ sơ với bộ phận phụ trách suất ăn.",
        "Ghi nhận việc đối chiếu và báo lại nếu thông tin còn thiếu hoặc khác nhau."],
    ["Nhắc lịch dùng thuốc", /nhắc (?:giờ |lịch )?(?:uống|dùng) thuốc/,
        "Cư dân nhận được lời nhắc theo lịch đã xác nhận.",
        "Đối chiếu lịch với điều dưỡng trước khi nhắc cư dân.",
        "Ghi nhận phản hồi và bàn giao các lần chưa xác nhận được."],
    ["Theo dõi huyết áp", /huyết áp/,
        "Bàn giao đầy đủ thông tin theo dõi huyết áp.",
        "Đối chiếu yêu cầu theo dõi với lịch đã được bác sĩ xác nhận.",
        "Ghi thời điểm, kết quả đo nếu có và nội dung cần bàn giao."],
    ["Theo dõi đường huyết", /đường huyết|đái tháo đường|tiểu đường/,
        "Thông tin đường huyết được ghi nhận theo kế hoạch đã xác nhận.",
        "Cùng điều dưỡng kiểm tra nội dung cần theo dõi theo chỉ định hiện có.",
        "Bàn giao thời điểm và kết quả đã ghi nhận, nếu có."],
    ["Hình thức sinh hoạt", /nhóm nhỏ|sinh hoạt ngắn/,
        "Cư dân tham gia hoạt động theo khả năng và sở thích.",
        "Để cư dân chọn hoạt động phù hợp với sở thích và dừng khi muốn.",
        "Ghi thời lượng tham gia và phản hồi sau hoạt động."],
    ["Hoạt động yêu thích", /nghe đài|đọc báo|chăm cây|nghe nhạc|đọc sách|chơi cờ/,
        "Duy trì sở thích cá nhân trong lịch sinh hoạt.",
        "Trao đổi với cư dân để bố trí hoạt động vào lúc thuận tiện.",
        "Ghi mức độ tham gia và mong muốn cho lần sau."]
];

function handoffMatches(sources) {
    const matches = new Map();
    for (const [source, text] of sources) {
        for (const line of (text || "").split(/[\n;.!?]+/)) {
            const detail = line.trim();
            if (!detail || /^(nhóm máu|tiền sử gia đình|đang điều trị|thuốc đang dùng|thể lực|kết luận sức khỏe|hồ sơ giả lập)/i.test(detail)) continue;
            if (/không(?! gian)|chưa|phủ nhận|loại trừ|gia đình có|nghi ngờ|đã hết|từ chối/i.test(detail)) continue;
            const lower = detail.toLowerCase();
            for (const rule of handoffRules) {
                const [title, pattern] = rule;
                if (matches.has(title) || !pattern.test(lower)) continue;
                if (source === "Dị ứng" && title !== "Đối chiếu dị ứng thực phẩm") continue;
                if (title === "Đối chiếu dị ứng thực phẩm" && source !== "Dị ứng" && !lower.includes("dị ứng")) continue;
                if (title === "Hoạt động yêu thích" && (source !== "Nhu cầu tiếp nhận" || /nhóm nhỏ|thuốc|dị ứng/.test(lower))) continue;
                if (title === "Theo dõi huyết áp" && !/tăng huyết áp|đo huyết áp|theo dõi huyết áp|huyết áp cao|hạ huyết áp/.test(lower)) continue;
                matches.set(title, {rule, source, detail});
            }
        }
    }
    return [...matches.values()];
}

// Only carry recognized preferences into the draft, never entire intake notes.
const handoffPreferences = new Map([
    ["Hoạt động yêu thích", /(?:nghe đài|đọc báo|chăm cây|nghe nhạc|đọc sách|chơi cờ)(?: vào buổi (?:sáng|chiều|tối)| sau bữa (?:sáng|trưa|tối))?/g],
    ["Hình thức sinh hoạt", /sinh hoạt ngắn|nhóm nhỏ/g],
    ["Lịch sinh hoạt", /làm quen lịch sinh hoạt(?: trong tuần đầu)?|sắp xếp thời gian sinh hoạt/g],
    ["Đồ dùng cá nhân", /chuẩn bị đồ dùng cá nhân|sắp xếp vật dụng|giữ cách bố trí vật dụng nhất quán/g],
    ["Theo dõi huyết áp", /theo dõi huyết áp (?:sáng và tối|sáng tối|buổi sáng|buổi tối)/g],
    ["Vệ sinh cá nhân", /tắm rửa|thay quần áo|đánh răng/g]
]);

function handoffSection({rule, detail, source}) {
    const [title, , goal, help, track] = rule;
    const pattern = handoffPreferences.get(title);
    const items = source === "Nhu cầu tiếp nhận" && pattern && detail.toLowerCase().match(pattern);
    const preference = items ? "\nNhu cầu khi tiếp nhận: " + [...new Set(items)].join(", ") + "." : "";
    return "• " + title + preference + "\nMục tiêu: " + goal + "\nHỗ trợ: " + help + "\nTheo dõi: " + track;
}

function initExamBuilder(panel) {
    const fields = panel.closest("form").elements;
    const {recommendation, symptoms, findings} = fields;
    const list = panel.querySelector("[data-handoff-matches]");
    const generate = panel.querySelector("[data-generate-handoff]");
    const note = panel.querySelector("[data-handoff-note]");
    const status = panel.querySelector("[data-exam-plan-status]");
    const intake = id => document.getElementById("exam-intake-" + id)?.textContent || "";
    let options = [];
    let draftSources = null;

    const selected = () => options.filter(item => item.box.checked);
    const signature = () => JSON.stringify(selected().map(item => item.key));
    function update() {
        const count = selected().length;
        generate.disabled = !count;
        generate.textContent = count ? "Tạo bản nháp từ " + count + " mục" : "Chọn mục để tạo bản nháp";
        if (note.value.trim() && draftSources && draftSources !== signature()) {
            status.textContent = "Căn cứ đã thay đổi. Hãy kiểm tra bản nháp hoặc tạo lại trước khi thêm.";
        } else {
            status.textContent = "";
        }
    }
    function refresh() {
        const checked = new Set(selected().map(item => item.key));
        const matches = handoffMatches([
            ["Dị ứng", intake("allergy")], ["Nhu cầu tiếp nhận", intake("needs")],
            ["Chẩn đoán", findings.value], ["Triệu chứng", symptoms.value],
            ["Tiền sử", intake("history")]
        ]);
        list.replaceChildren();
        options = matches.map(match => {
            const key = JSON.stringify([match.rule[0], match.source, match.detail]);
            const label = document.createElement("label");
            const box = document.createElement("input");
            box.type = "checkbox";
            box.checked = checked.has(key);
            const text = document.createElement("span");
            text.textContent = match.rule[0];
            const hint = document.createElement("small");
            hint.textContent = match.source + " · " + match.detail;
            text.append(hint);
            label.append(box, text);
            list.append(label);
            return {...match, box, key};
        });
        panel.querySelector("[data-handoff-empty]").hidden = matches.length > 0;
        update();
    }
    list.addEventListener("change", update);
    for (const field of [findings, symptoms]) field.addEventListener("input", refresh);
    generate.addEventListener("click", () => {
        const draft = selected().map(handoffSection).join("\n\n");
        if (!draft) return;
        if (note.value.trim() && !window.confirm("Thay phần đang soạn bằng bản nháp mới? Khuyến nghị đã thêm sẽ được giữ nguyên.")) return;
        note.value = draft;
        draftSources = signature();
        status.textContent = "Kiểm tra và chỉnh nội dung theo kết quả khám trước khi thêm.";
        note.focus();
    });
    panel.querySelector("[data-add-handoff]").addEventListener("click", () => {
        const section = note.value.trim();
        if (!section) {
            status.textContent = "Hãy tạo bản nháp hoặc nhập nội dung cần bàn giao.";
            note.focus();
            return;
        }
        if (draftSources && draftSources !== signature() &&
            !window.confirm("Nguồn hoặc lựa chọn đã thay đổi. Bạn đã rà soát và muốn dùng nội dung đang soạn?")) return;
        const current = recommendation.value.trim();
        const parts = section.split(/\n(?=• )/).map(part => part.trim());
        const existing = current.split(/\n(?=• )/).map(part => part.trim());
        const additions = parts.filter(part => !existing.includes(part));
        const next = [current, ...additions].filter(Boolean).join("\n\n");
        if (next.length > recommendation.maxLength) {
            status.textContent = "Khuyến nghị vượt giới hạn 6.000 ký tự. Hãy rút gọn trước khi thêm.";
            return;
        }
        recommendation.value = next;
        recommendation.dispatchEvent(new Event("input"));
        note.value = "";
        draftSources = null;
        for (const item of options) item.box.checked = false;
        update();
        status.textContent = additions.length ? "Đã thêm vào ô Khuyến nghị chăm sóc phía trên. Hãy rà soát trước khi hoàn tất khám." : "Nội dung này đã có trong khuyến nghị.";
    });
    panel.closest("form").addEventListener("submit", event => {
        if (!note.value.trim()) return;
        event.preventDefault();
        status.textContent = "Hãy thêm bản nháp vào khuyến nghị hoặc xóa phần đang soạn trước khi hoàn tất khám.";
        note.focus();
    });
    refresh();
    panel.hidden = false;
}

if (typeof document !== "undefined") {
    document.querySelectorAll("[data-exam-plan-builder]").forEach(initExamBuilder);
}
if (typeof module !== "undefined") module.exports = {handoffMatches, handoffSection};
