(() => {
    const editor = document.querySelector("[data-draft-editor]");
    if (!editor) return;

    const suggestions = editor.querySelector("[data-draft-suggestions]");
    const description = editor.elements.namedItem("description");
    const category = suggestions.querySelector("[data-draft-category]");
    const list = suggestions.querySelector("[data-draft-list]");
    const template = suggestions.querySelector("[data-draft-template]");
    const insert = suggestions.querySelector("[data-draft-insert]");
    const selection = suggestions.querySelector("[data-draft-selection]");
    const status = suggestions.querySelector("[data-draft-status]");
    const fallback = editor.querySelector("[data-draft-fallback]");
    const caregiver = "Nhân viên chăm sóc";
    const activities = [
        ["Ăn uống", "Hỗ trợ bữa chính", "Chuẩn bị bữa ăn và ghi nhận lượng ăn.", "Theo giờ bữa chính", caregiver,
            "Chuẩn bị tư thế ngồi và dụng cụ phù hợp. Hỗ trợ theo khả năng tự ăn và chế độ đã thống nhất. Ghi nhận phần ăn đã dùng và khó khăn nếu có."],
        ["Ăn uống", "Hỗ trợ uống nước", "Chuẩn bị nước và ghi nhận lượng nước uống khi cần.", "Theo lịch sinh hoạt", caregiver,
            "Chuẩn bị nước trong tầm với và nhắc uống theo kế hoạch đã thống nhất. Nếu có chỉ định hạn chế dịch, thực hiện đúng chỉ định và báo điều dưỡng nếu người già từ chối hoặc khó uống."],
        ["Vệ sinh và di chuyển", "Hỗ trợ vệ sinh cá nhân", "Vệ sinh, thay đồ và hỗ trợ theo khả năng tự thực hiện.", "Buổi sáng hoặc khi cần", caregiver,
            "Chuẩn bị đồ dùng cá nhân, hỗ trợ vệ sinh và thay đồ. Tôn trọng sự riêng tư, để người già tự làm phần phù hợp với khả năng."],
        ["Vệ sinh và di chuyển", "Hỗ trợ di chuyển", "Chuẩn bị lối đi và kiểm tra dụng cụ hỗ trợ.", "Khi cần di chuyển", caregiver,
            "Kiểm tra lối đi và dụng cụ hỗ trợ. Hỗ trợ đứng lên, ngồi xuống hoặc đi lại theo mức hỗ trợ đã thống nhất. Báo điều dưỡng khi có khó khăn mới."],
        ["Sinh hoạt và nghỉ ngơi", "Hoạt động theo sở thích", "Chọn hoạt động phù hợp và ghi nhận mức tham gia.", "Theo lịch sinh hoạt", caregiver,
            "Trao đổi để chọn hoạt động người già muốn tham gia. Chuẩn bị không gian phù hợp và ghi nhận phản hồi, mức tham gia hoặc lý do từ chối."],
        ["Sinh hoạt và nghỉ ngơi", "Chuẩn bị giờ nghỉ", "Điều chỉnh môi trường và ghi nhận giấc ngủ.", "Trước giờ nghỉ", caregiver,
            "Giữ không gian yên tĩnh, kiểm tra vật dụng cần thiết trong tầm với và ghi nhận những thay đổi về giấc ngủ để bàn giao."],
        ["Theo dõi và bàn giao", "Theo dõi thay đổi sức khỏe", "Ghi nhận dấu hiệu mới và báo điều dưỡng.", "Khi có thay đổi", "Nhân viên chăm sóc và Điều dưỡng",
            "Ghi thời điểm và mô tả thay đổi quan sát được trong ăn uống, vận động hoặc sinh hoạt. Báo điều dưỡng để đánh giá theo quy trình của trung tâm."],
        ["Theo dõi và bàn giao", "Bàn giao cuối ca", "Tóm tắt việc đã làm và nội dung cần tiếp tục.", "Cuối ca", caregiver,
            "Ghi hoạt động đã thực hiện, phản hồi của người già và việc cần tiếp tục hoặc theo dõi. Bàn giao cho nhân viên phụ trách ca sau."],
        ["Theo dõi và bàn giao", "Khuyến nghị của bác sĩ", "Tham chiếu khuyến nghị đã lưu trong hồ sơ khám.", "", "Chưa xác định",
            suggestions.querySelector("[data-doctor-note]").value.trim()]
    ];

    function option(value, label) {
        const item = document.createElement("option");
        item.value = value;
        item.textContent = label;
        category.append(item);
    }

    function writeBlock(activity, legacy = false) {
        const {title, frequency, owner, instructions} = activity;
        if (!legacy) {
            return ["• " + title, frequency.value.trim() && "Thời điểm: " + frequency.value.trim(),
                owner.value !== "Chưa xác định" && "Phụ trách: " + owner.value,
                "Hướng dẫn: " + instructions.value.trim()].filter(Boolean).join("\n");
        }
        const details = [frequency.value.trim(), owner.value === "Chưa xác định" ? "" : owner.value]
            .filter(Boolean).join(" · ");
        return "• " + title + (details ? " (" + details + ")" : "") + "\n" + instructions.value.trim();
    }

    function refresh() {
        const count = cards.filter((item) => item.selected.checked).length;
        insert.disabled = count === 0;
        selection.textContent = count > 0 ? "Đã chọn " + count + " hoạt động" : "";
    }

    category.replaceChildren();
    option("", "Tất cả nhóm");
    new Set(activities.map(([group]) => group)).forEach((group) => option(group, group));
    category.value = activities[0][0];

    const cards = activities.map(([group, title, summary, timing, responsible, guidance]) => {
        const element = template.content.firstElementChild.cloneNode(true);
        const selected = element.querySelector("[data-select]");
        const fields = element.querySelector(".draft-template-fields");
        const frequency = element.querySelector("[data-frequency]");
        const owner = element.querySelector("[data-owner]");
        const instructions = element.querySelector("[data-instructions]");
        element.querySelector("[data-title]").textContent = title;
        element.querySelector("[data-summary]").textContent = summary;
        frequency.value = timing;
        owner.value = responsible;
        instructions.value = guidance;
        selected.addEventListener("change", () => {
            fields.hidden = !selected.checked;
            refresh();
        });
        list.append(element);
        return {group, title, element, selected, frequency, owner, instructions};
    });

    function filter() {
        cards.forEach((item) => {
            item.element.hidden = category.value !== "" && item.group !== category.value;
        });
    }

    category.addEventListener("change", filter);
    insert.addEventListener("click", () => {
        const selectedCards = cards.filter((item) => item.selected.checked);
        const invalid = selectedCards.find((item) => !item.instructions.value.trim());
        if (invalid) {
            category.value = invalid.group;
            filter();
            invalid.instructions.focus();
            status.textContent = "Hãy nhập hướng dẫn cho “" + invalid.title + "”.";
            return;
        }

        const current = description.value;
        const existing = new Set(current.trim().split(/\n(?=• )/).map((block) => block.trim()));
        const additions = selectedCards.filter(item => !existing.has(writeBlock(item, true)))
            .map(item => writeBlock(item)).filter(block => !existing.has(block));
        if (additions.length === 0) {
            status.textContent = "Bản nháp đã có đầy đủ các hoạt động được chọn.";
            return;
        }

        const next = current + (current && !current.endsWith("\n") ? "\n" : "") + additions.join("\n");
        const timetable = editor.querySelector(".draft-schedule-preview")?.textContent || "";
        if (next.length + (timetable ? timetable.length + 1 : 0) > description.maxLength) {
            status.textContent = "Nội dung kế hoạch vượt quá 6.000 ký tự. Vui lòng rút gọn nội dung.";
            return;
        }

        description.value = next;
        description.closest("label").scrollIntoView({block: "nearest"});
        selectedCards.forEach((item) => {
            item.selected.checked = false;
            item.element.querySelector(".draft-template-fields").hidden = true;
        });
        refresh();
        status.textContent = "Đã thêm " + additions.length + " hoạt động vào bản nháp.";
    });

    filter();
    refresh();
    category.disabled = false;
    suggestions.hidden = false;
    fallback.hidden = true;
})();
