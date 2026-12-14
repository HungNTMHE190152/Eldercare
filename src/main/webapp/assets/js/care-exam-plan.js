const examBuilder = document.querySelector("[data-exam-plan-builder]");
if (examBuilder) {
    const form = examBuilder.closest("form");
    const recommendation = form.elements.namedItem("recommendation");
    const category = examBuilder.querySelector("[data-handoff-category]");
    const note = examBuilder.querySelector("[data-handoff-note]");
    const status = examBuilder.querySelector("[data-exam-plan-status]");
    examBuilder.hidden = false;

    const templates = {
        "Hỗ trợ sinh hoạt": ["Duy trì việc người cao tuổi muốn tự thực hiện.", "Thống nhất việc cần hỗ trợ trong sinh hoạt.", "Ghi mức hỗ trợ thực tế và phản hồi."],
        "Ăn uống": ["Duy trì nếp ăn uống phù hợp với mong muốn đã trao đổi.", "Hỗ trợ bữa ăn theo nội dung đã thống nhất với nhóm chăm sóc.", "Ghi nhận khó khăn và phản hồi trong bữa ăn."],
        "Vệ sinh cá nhân": ["Duy trì thói quen vệ sinh và sự riêng tư.", "Thống nhất phần người cao tuổi muốn tự làm và phần cần hỗ trợ.", "Ghi nhận mức độ hỗ trợ thực tế."],
        "Di chuyển": ["Hỗ trợ người cao tuổi đến nơi họ cần trong sinh hoạt.", "Hỗ trợ theo mức và tình huống bác sĩ đã xác nhận.", "Ghi mức hỗ trợ thực tế và khó khăn cần bàn giao."],
        "Theo dõi và bàn giao": ["Nhóm chăm sóc nắm được thay đổi cần xử lý.", "Ghi nhận nội dung theo dõi đã được bác sĩ xác định.", "Bàn giao thay đổi và thời điểm phát sinh cho người phụ trách."],
        "Lưu ý khác": ["", "", ""]
    };

    examBuilder.querySelector("[data-generate-handoff]").addEventListener("click", () => {
        const template = templates[category.value];
        if (!template) {
            status.textContent = "Chọn một nhu cầu đã xác nhận.";
            category.focus();
            return;
        }
        if (note.value.trim() && !window.confirm("Thay nội dung đang soạn bằng bản nháp cho nhu cầu đã chọn?")) return;
        const headings = ["Mục tiêu", "Hỗ trợ", "Theo dõi"];
        note.value = headings.map((heading, index) => heading + ": " + template[index]).join("\n");
        status.textContent = "Chỉnh bản nháp theo mục tiêu và mức hỗ trợ của người cao tuổi trước khi thêm.";
        note.focus();
    });

    examBuilder.querySelector("[data-add-handoff]").addEventListener("click", () => {
        if (!category.value) {
            status.textContent = "Chọn một nhu cầu đã xác nhận.";
            category.focus();
            return;
        }
        if (!note.value.trim() || /^(Mục tiêu|Hỗ trợ|Theo dõi):[^\S\r\n]*$/m.test(note.value)) {
            status.textContent = "Nhập nội dung cần bàn giao.";
            note.focus();
            return;
        }
        const section = "• " + category.value + "\n" + note.value.trim();
        const next = [recommendation.value.trim(), section].filter(Boolean).join("\n\n");
        if (next.length > recommendation.maxLength) {
            status.textContent = "Khuyến nghị vượt giới hạn 6.000 ký tự. Hãy rút gọn trước khi thêm.";
            return;
        }
        recommendation.value = next;
        recommendation.dispatchEvent(new Event("input")); // lets the box grow to fit the added text
        note.value = "";
        status.textContent = "Đã thêm vào khuyến nghị bên dưới.";
    });
    form.addEventListener("submit", event => {
        if (!note.value.trim()) return;
        event.preventDefault();
        status.textContent = "Bạn còn nội dung đang soạn. Hãy thêm vào khuyến nghị hoặc xóa phần đang soạn trước khi hoàn tất khám.";
        note.focus();
    });
}
