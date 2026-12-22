document.querySelectorAll("[data-shift-preview]").forEach(panel => {
    const at = panel.closest("form").elements.at;
    const shifts = Array.from(panel.querySelectorAll("[data-start]"));
    function previewShift() {
        const time = panel.closest("form").querySelector("[data-work-time]")?.value || at.value.slice(11, 16);
        const shift = shifts.find(item => time >= item.dataset.start && time < item.dataset.end);
        const error = time && !shift ? "Giờ này nằm ngoài ca làm việc. Hãy chọn giờ khác." : "";
        const clock = panel.closest("form").querySelector("[data-work-time]");
        (clock || at).setCustomValidity(error);
        panel.classList.toggle("invalid-shift", !!error);
        if (clock) document.querySelectorAll("[data-shift-start]").forEach(row =>
            row.classList.toggle("selected-shift", row.dataset.shiftStart === shift?.dataset.start));
        panel.querySelector("output").textContent = error || shift?.textContent || "Tự xác định theo giờ thực hiện";
    }
    at.addEventListener("input", previewShift);
    previewShift();
});
const assignmentForm = document.querySelector("[data-assignment-form]");
if (assignmentForm) {
    const { type, employee, category } = assignmentForm.elements;
    const staffNote = document.getElementById("assignment-staff-note");

    function filterStaff() {
        const nursing = type.value === "NURSING";
        const position = nursing ? "Nurse" : "Caregiver";
        let count = 0;
        for (const option of employee.options) {
            if (!option.value) continue;
            option.hidden = option.disabled = option.dataset.position.toLowerCase() !== position.toLowerCase();
            if (!option.disabled) count++;
        }
        if (employee.selectedOptions[0]?.disabled) employee.value = "";

        const medication = category.querySelector('option[value="MEDICATION"]');
        if (medication) {
            medication.hidden = medication.disabled = !nursing;
            if (medication.selected && !nursing) {
                category.value = "";
            }
        }
        const role = nursing ? "điều dưỡng" : "nhân viên chăm sóc";
        staffNote.textContent = count
            ? count + " " + role + " đang hoạt động. Lịch được kiểm tra khi lưu."
            : "Chưa có " + role + " đang hoạt động.";
    }

    const form = assignmentForm;
    const {title, description, at} = form.elements;
    const picker = form.querySelector("#assignment-activity");
    const hint = form.querySelector("#assignment-source-help");
    const day = form.querySelector("[data-work-date]");
    const clock = form.querySelector("[data-work-time]");
    const ticket = document.querySelector(".assignment-ticket");
    const earliest = at.min;
    day.min = earliest.slice(0, 10);
    day.max = at.max.slice(0, 10);
    day.value = at.value.slice(0, 10);
    clock.value = at.value.slice(11, 16);
    day.required = clock.required = true;
    at.closest("label").hidden = true;
    at.type = "hidden";
    day.closest(".assignment-clock").hidden = false;

    function syncTime() {
        clock.min = day.value === day.min ? earliest.slice(11, 16) : "";
        at.value = day.value && clock.value ? day.value + "T" + clock.value : "";
        at.dispatchEvent(new Event("input"));
    }

    const templates = new Map(Array.from(picker.querySelectorAll("[data-category]"), option =>
        [option.textContent.trim(), {title: option.textContent.trim(), ...option.dataset}]));
    const aliases = new Map([
        ...["Hỗ trợ bữa sáng", "Hỗ trợ bữa trưa", "Hỗ trợ bữa tối", "Hỗ trợ bữa chính", "Hỗ trợ uống nước"]
            .map(label => [label, "MEAL"]),
        ["Hoạt động theo sở thích", "RECREATION"], ["Chuẩn bị giờ nghỉ", "REST"],
        ["Theo dõi thay đổi sức khỏe", "HEALTH"], ["Bàn giao cuối ca", "OTHER"]
    ]);
    function classify(name) {
        const key = name.replace(/ \([^()]* · [^()]*\)$/, "").trim();
        return templates.get(key) || {category: aliases.get(key) || "", type: "DAILY_CARE"};
    }

    const activities = Array.from(document.querySelectorAll(
        ".assignment-activities .plan-activity, .assignment-activities .plan-activity-note"
    )).flatMap(block => {
        const title = block.querySelector("h3")?.textContent.trim() ?? "";
        const description = (block.querySelector("p") ?? (block.matches("p") ? block : null))?.textContent.trim() ?? "";
        const date = title.match(/^Lịch riêng ngày (\d{4}-\d{2}-\d{2})$/)?.[1];
        if (title === "Lịch chăm sóc hằng ngày" || date) {
            return description.split(/\r?\n/).flatMap(line => {
                const slot = line.match(/^(\d{2}:\d{2}) · (.+)$/);
                return slot ? [{title: slot[2], description: "", time: slot[1], date}] : [];
            });
        }
        return [{title, description}];
    });

    const groups = new Map();
    const firstTemplate = picker.querySelector("optgroup");
    activities.forEach((item, index) => {
        const groupName = item.date ? "Ngày " + item.date.split("-").reverse().join("/")
            : item.time ? "Lịch hằng ngày" : "Hoạt động trong kế hoạch";
        if (!groups.has(groupName)) {
            const group = document.createElement("optgroup");
            group.label = groupName;
            picker.insertBefore(group, firstTemplate);
            groups.set(groupName, group);
        }
        const label = item.time ? item.time + " · " + item.title : item.title || item.description.slice(0, 70);
        groups.get(groupName).append(new Option(label, String(index)));
    });
    picker.closest("[data-plan-source]").hidden = false;
    ticket.hidden = false;

    function preview() {
        ticket.querySelector("[data-summary-title]").textContent = title.value.trim() || "Chưa đặt tên công việc";
        ticket.querySelector("[data-summary-category]").textContent =
            type.selectedOptions[0].textContent + " · " + category.selectedOptions[0].textContent;
        ticket.querySelector("[data-summary-time]").textContent =
            (day.value ? day.value.split("-").reverse().join("/") : "Chưa chọn ngày") + " · " + (clock.value || "--:--");
        ticket.querySelector("[data-summary-staff]").textContent = employee.value
            ? employee.selectedOptions[0].textContent.split(" · ")[0] : "Chưa chọn nhân viên";
    }

    let previous = "";
    let generated = "";
    picker.addEventListener("change", () => {
        const item = templates.get(picker.value) || activities[picker.value];
        if (!item) {
            previous = "";
            hint.textContent = "Nhập tên, chọn vai trò và nhóm chăm sóc bên dưới.";
            title.focus();
            return;
        }
        if (title.value.trim() && title.value !== generated && title.value !== item.title &&
                !window.confirm("Thay tên và nhóm công việc đang nhập bằng mục vừa chọn?")) {
            picker.value = previous;
            return;
        }
        previous = picker.value;
        const preset = classify(item.title);
        const instructions = item.description || "";
        const owner = instructions.match(/^Phụ trách: (.+)$/m)?.[1];
        type.value = owner === "Điều dưỡng" || preset.category === "MEDICATION" ? "NURSING"
            : owner === "Nhân viên chăm sóc" ? "DAILY_CARE" : preset.type;
        category.value = preset.category;
        filterStaff();
        title.value = generated = item.title.slice(0, title.maxLength);
        if (description.value !== instructions && (!description.value ||
                window.confirm("Thay lưu ý hiện tại bằng nội dung của mục vừa chọn?"))) {
            description.value = instructions;
        }
        if (item.date) day.value = item.date;
        if (item.time) clock.value = item.time;
        syncTime();
        hint.textContent = !preset.category ? "Hãy chọn nhóm chăm sóc và kiểm tra vai trò phụ trách."
            : item.time && !item.date ? "Hoạt động hằng ngày. Mỗi lần lưu chỉ giao việc cho ngày bạn chọn."
            : "Đã điền nội dung. Kiểm tra ngày, giờ và người phụ trách trước khi lưu.";
        if (item.title.length > title.maxLength || description.value.length > description.maxLength)
            hint.textContent = "Nội dung dài. Hãy kiểm tra tên và rút gọn hướng dẫn trước khi lưu.";
        preview();
    });
    title.addEventListener("input", () => {
        const preset = classify(title.value);
        if (preset.category) {
            category.value = preset.category;
            type.value = preset.type;
            filterStaff();
        } else if (previous) {
            category.value = "";
        }
        if (title.value !== generated) {
            previous = picker.value = generated = "";
            hint.textContent = "Kiểm tra nhóm và vai trò cho công việc vừa nhập.";
        }
    });
    type.addEventListener("change", filterStaff);
    day.addEventListener("input", syncTime);
    clock.addEventListener("input", syncTime);
    form.addEventListener("input", () => {
        description.setCustomValidity(description.value.length > description.maxLength
            ? "Rút gọn hướng dẫn còn tối đa 4.000 ký tự." : "");
        preview();
    });
    form.addEventListener("change", preview);
    filterStaff();
    syncTime();
    preview();
}
