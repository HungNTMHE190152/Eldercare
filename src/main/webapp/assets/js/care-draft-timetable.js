document.querySelectorAll("[data-draft-timetable]").forEach(panel => {
    const form = panel.closest("form");
    const {description, starts, ends} = form.elements;
    const date = panel.querySelector("[data-specific-day]");
    const rows = panel.querySelector("[data-timetable-rows]");
    const heading = panel.querySelector("[data-day-heading]");
    const template = panel.querySelector("[data-timetable-row]");
    const status = panel.querySelector("[data-timetable-status]");
    const reset = panel.querySelector("[data-reset-day]");
    const regular = "Lịch chăm sóc hằng ngày";
    const individual = "Lịch riêng ngày ";
    const blocks = () => description.value.split(/\n(?=• )/);
    const scheduleHeading = /^• (Lịch chăm sóc hằng ngày|Lịch riêng ngày \d{4}-\d{2}-\d{2})(?:\r?\n|$)/;
    const schedule = new Map();
    let day = "";
    let changed = false;

    for (const block of blocks()) {
        const match = block.match(scheduleHeading);
        if (!match) continue;
        const key = match[1] === regular ? "" : match[1].slice(individual.length);
        const slots = block.slice(match[0].length).split(/\r?\n/).flatMap(line => {
            const slot = line.match(/^(\d{2}:\d{2}) · (.+)$/);
            return slot ? [[slot[1], slot[2]]] : [];
        });
        schedule.set(key, slots);
    }

    const defaults = () => [
        ["07:00", "Hỗ trợ vệ sinh cá nhân"],
        ["08:00", "Hỗ trợ bữa sáng"],
        ["11:30", "Hỗ trợ bữa trưa"],
        ["15:00", "Hoạt động theo sở thích"],
        ["17:30", "Hỗ trợ bữa tối"],
        ["20:00", "Chuẩn bị giờ nghỉ"]
    ];

    function readRows() {
        return Array.from(rows.children, row => [
            row.querySelector("[data-slot-time]").value,
            row.querySelector("[data-slot-title]").value.trim()
        ]);
    }

    function render() {
        const slots = schedule.get(day) ?? schedule.get("") ?? [];
        heading.textContent = day ? individual + day.split("-").reverse().join("/") : regular;
        reset.hidden = !day || !schedule.has(day);
        rows.replaceChildren();
        for (const [time, title] of slots) {
            const row = template.content.firstElementChild.cloneNode(true);
            row.querySelector("[data-slot-time]").value = time;
            row.querySelector("[data-slot-title]").value = title;
            rows.append(row);
        }
    }

    function setSlots(slots) {
        schedule.set(day, slots);
        changed = true;
        render();
    }

    function updateDates() {
        date.min = starts.value;
        date.max = ends.value;
        date.disabled = !starts.value || !ends.value || starts.value > ends.value;
        if (day && (day < date.min || day > date.max || date.disabled)) {
            day = "";
            date.value = "";
            render();
        }
        if (form.matches("[data-draft-editor]") && !changed && !schedule.size && !date.disabled) {
            setSlots(defaults());
        }
    }

    date.addEventListener("change", () => {
        if (!date.checkValidity()) {
            date.reportValidity();
            return;
        }
        day = date.value;
        render();
    });
    panel.querySelector("[data-default-day]").addEventListener("click", () => {
        day = "";
        date.value = "";
        render();
    });
    starts.addEventListener("change", updateDates);
    ends.addEventListener("change", updateDates);
    rows.addEventListener("input", () => {
        schedule.set(day, readRows());
        reset.hidden = !day;
        changed = true;
    });
    rows.addEventListener("click", event => {
        const button = event.target.closest("[data-remove-slot]");
        if (!button) return;
        button.closest(".timetable-editor-row").remove();
        setSlots(readRows());
    });
    panel.querySelector("[data-generate-slots]").addEventListener("click", () => {
        if (!readRows().length || window.confirm("Thay các khung giờ đang xem bằng lịch mẫu?")) setSlots(defaults());
    });
    panel.querySelector("[data-add-slot]").addEventListener("click", () => {
        setSlots([...readRows(), ["", ""]]);
        rows.lastElementChild.querySelector("[data-slot-time]").focus();
    });
    reset.addEventListener("click", () => {
        schedule.delete(day);
        changed = true;
        render();
    });

    form.addEventListener("submit", event => {
        if (!changed && !schedule.size && description.value.trim()) return;
        status.textContent = "";
        const output = blocks().filter(block => !scheduleHeading.test(block)).join("\n").trim();
        const entries = [...schedule].sort(([a], [b]) => a.localeCompare(b));
        const additions = [];
        for (const [key, slots] of entries) {
            if (key && (key < starts.value || key > ends.value)) {
                if (window.confirm("Bỏ lịch riêng ngày " + key.split("-").reverse().join("/") + " vì nằm ngoài kỳ áp dụng?")) continue;
                status.textContent = "Lịch riêng ngày " + key.split("-").reverse().join("/")
                    + " nằm ngoài kỳ áp dụng. Hãy điều chỉnh lại ngày bắt đầu hoặc ngày kết thúc.";
                break;
            }
            if (slots.some(([time, title]) => !time || !title)) {
                day = key;
                date.value = key;
                render();
                status.textContent = "Điền giờ và tên hoạt động cho mọi khung giờ, hoặc xóa dòng còn trống.";
                break;
            }
            if (!key && !slots.length) continue;
            const header = key ? individual + key : regular;
            const content = slots.length
                ? [...slots].sort(([a], [b]) => a.localeCompare(b)).map(([time, title]) => time + " · " + title).join("\n")
                : "Không có khung giờ chăm sóc dự kiến.";
            additions.push("• " + header + "\n" + content);
        }
        const next = [output, ...additions].filter(Boolean).join("\n");
        if (!status.textContent && next.length > description.maxLength) {
            status.textContent = "Thời khóa biểu và nội dung kế hoạch vượt giới hạn 6.000 ký tự. Hãy rút gọn nội dung.";
        }
        if (!status.textContent && !next) {
            status.textContent = "Thêm khung giờ hoặc nhập nội dung chăm sóc trước khi lưu.";
        }
        if (status.textContent) {
            event.preventDefault();
            status.scrollIntoView({block: "nearest"});
        } else {
            description.value = next;
        }
    });

    if (description.required) description.required = false;
    panel.hidden = false;
    render();
    updateDates();
});
