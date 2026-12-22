(() => {
    const form = document.querySelector("[data-family-feedback]");
    if (!form) return;
    const {feedbackChange: kind, feedbackScope: activity, feedbackTiming: time, feedbackNote: note} = form.elements;
    const fields = form.querySelector("[data-feedback-fields]");
    const {feedbackStart: start, feedbackEnd: end} = form.elements;
    const dates = form.querySelector("[data-feedback-dates]");
    const review = form.querySelector("[data-feedback-review]");
    const help = {
        TIMING: "Chọn hoạt động rồi ghi giờ mới hoặc số lần mong muốn. Nếu chỉ đổi một ngày, hãy ghi rõ ngày đó.",
        SUPPORT: "Chọn hoạt động và mô tả phần người thân tự làm được, phần cần nhân viên giúp.",
        ADD: "Mô tả hoạt động muốn thêm. Bạn có thể để trung tâm đề xuất giờ phù hợp.",
        DATES: "Chọn một hoặc cả hai ngày. Để trống ngày bạn muốn giữ nguyên.",
        REVIEW: "Ghi rõ điều bạn muốn trung tâm giải thích hoặc xem xét trong kế hoạch này."
    };
    const submit = form.querySelector("button[value=feedback]");
    const drafts = new Map();
    let previous = kind.value;

    function show(input, visible, required, label, example) {
        const row = input.closest("label");
        row.hidden = !visible;
        input.disabled = !visible;
        input.required = visible && required;
        if (label) {
            row.querySelector("span").textContent = label + (required ? "" : " (không bắt buộc)");
            input.placeholder = example;
        }
    }

    function preview() {
        const type = kind.value;
        const dateText = value => value.split("-").reverse().join("/");
        const missing = !start.disabled && !start.value && !end.value;
        start.setCustomValidity(missing ? "Chọn ít nhất một ngày muốn thay đổi." : "");
        end.setCustomValidity(!end.disabled && start.value && end.value && end.value < start.value
            ? "Ngày kết thúc không được trước ngày bắt đầu." : "");
        for (const input of [activity, time, note]) {
            input.setCustomValidity(input.required && input.value && !input.value.trim()
                ? "Vui lòng nhập nội dung." : "");
        }
        const slot = activity.value.match(/^(Hằng ngày|\d{2}\/\d{2}\/\d{4}) · (\d{2}):(\d{2}) · /);
        let example = "Ví dụ: 8 giờ mỗi sáng hoặc 2 lần mỗi ngày.";
        if (type === "TIMING" && slot) {
            const minutes = Number(slot[2]) * 60 + Number(slot[3]);
            const suggested = minutes < 1410 ? minutes + 30 : minutes - 30;
            const clock = [Math.floor(suggested / 60), suggested % 60].map(v => String(v).padStart(2, "0")).join(":");
            example = "Ví dụ: Đổi từ " + slot[2] + ":" + slot[3] + " sang " + clock
                + (slot[1] === "Hằng ngày" ? " hằng ngày." : " ngày " + slot[1] + ".");
        }
        form.querySelector("[data-time-example]").textContent = example;
        const lines = [kind.selectedOptions[0]?.textContent];
        if (!activity.disabled && activity.value.trim()) lines.push("Hoạt động: " + activity.value.trim());
        if (!time.disabled && time.value.trim()) lines.push("Mong muốn: " + time.value.trim());
        if (!start.disabled && start.value) lines.push("Bắt đầu: " + dateText(start.value));
        if (!end.disabled && end.value) lines.push("Kết thúc: " + dateText(end.value));
        if (note.value.trim()) lines.push(note.value.trim());
        review.querySelector("[data-feedback-preview]").textContent = lines.join("\n");
    }

    function update() {
        const type = kind.value;
        if (previous !== type) {
            drafts.set(previous, [activity.value, time.value, note.value]);
            [activity.value, time.value, note.value] = drafts.get(type) || ["", "", ""];
            previous = type;
        }
        fields.hidden = submit.hidden = review.hidden = !type;
        dates.hidden = start.disabled = end.disabled = type !== "DATES";
        form.querySelector("[data-feedback-help]").textContent = help[type] || "";
        show(activity, type === "TIMING" || type === "SUPPORT", true);
        show(time, ["TIMING", "ADD"].includes(type), type !== "ADD",
            "Giờ hoặc số lần mong muốn", "Nhập giờ hoặc số lần");
        const [label, example] = {
            SUPPORT: ["Bạn muốn nhân viên hỗ trợ thế nào?", "Ví dụ: Để bố tự ăn, chỉ hỗ trợ khi bố cần."],
            ADD: ["Bạn muốn thêm hoạt động gì?", "Ví dụ: Thêm giờ chơi cờ cùng các bác trong khu."],
            REVIEW: ["Bạn muốn hỏi hoặc góp ý điều gì?", "Ví dụ: Ai sẽ hỗ trợ mẹ trong giờ ăn tối?"],
            DATES: ["Lý do đổi ngày", "Ví dụ: Gia đình muốn lùi ngày bắt đầu vì bố về thăm nhà."]
        }[type] || ["Lý do hoặc lưu ý thêm", "Ví dụ: Bố cần thêm thời gian chuẩn bị buổi sáng."];
        show(note, !!type, ["SUPPORT", "ADD", "REVIEW"].includes(type), label, example);
        fields.append((type === "ADD" ? time : note).closest("label"));
        preview();
    }

    kind.addEventListener("change", update);
    form.addEventListener("input", preview);
    update();
})();
