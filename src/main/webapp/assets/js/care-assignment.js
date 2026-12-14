const assignmentForm = document.querySelector("[data-assignment-form]");
if (assignmentForm) {
    const { type, employee, category, at, shift } = assignmentForm.elements;
    const staffNote = document.getElementById("assignment-staff-note");
    const shiftNote = document.getElementById("assignment-shift-note");
    const initialShiftNote = shiftNote.textContent;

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
                category.value = Array.from(category.options).find(option => !option.disabled)?.value ?? "";
            }
        }
        const role = nursing ? "điều dưỡng" : "nhân viên chăm sóc";
        staffNote.textContent = count
            ? count + " " + role + " đang hoạt động. Lịch được kiểm tra khi lưu."
            : "Chưa có " + role + " đang hoạt động.";
    }

    function updateShift(chooseShift) {
        const hourMinute = at.value.slice(11, 16);
        const shifts = Array.from(shift.options);
        const matching = hourMinute
            ? shifts.find(option => hourMinute >= option.dataset.start && hourMinute < option.dataset.end)
            : null;
        if (matching && chooseShift) shift.value = matching.value;
        const mismatch = matching && shift.value !== matching.value;
        const message = mismatch ? "Giờ thực hiện thuộc " + matching.textContent.trim() + "." : "";
        const outside = hourMinute && !matching ? "Giờ này nằm ngoài các khung ca. Chọn giờ thực hiện khác." : "";
        at.setCustomValidity(outside);
        shift.setCustomValidity(message);
        shiftNote.textContent = outside || message || initialShiftNote;
    }

    const catalog = assignmentForm.querySelector("[data-task-catalog]");
    if (catalog) {
        const templates = catalog.querySelector("select");
        const title = assignmentForm.elements.title;
        catalog.hidden = false;
        templates.addEventListener("change", () => {
            const template = templates.selectedOptions[0];
            if (!template?.dataset.type) return;

            if (title.value.trim() && title.value !== template.textContent.trim()
                    && !window.confirm("Đổi tên và nhóm công việc theo mục đã chọn?")) {
                templates.value = "";
                return;
            }
            title.value = template.textContent.trim();
            type.value = template.dataset.type;
            filterStaff();
            category.value = template.dataset.category;
            templates.value = "";
        });
    }

    type.addEventListener("change", filterStaff);
    at.addEventListener("input", () => updateShift(true));
    shift.addEventListener("change", () => updateShift(false));
    filterStaff();
    updateShift(false);
}

const activitySource = assignmentForm?.querySelector("[data-plan-source]");
if (activitySource) {
    const activitySelect = activitySource.querySelector("select");
    const applyActivity = activitySource.querySelector("[data-apply-activity]");
    const status = activitySource.querySelector("[data-activity-status]");
    const { title, description, at } = assignmentForm.elements;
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

    activitySource.hidden = activities.length === 0;
    activities.forEach((activity, index) => {
        const label = activity.time
            ? [activity.date ? activity.date.split("-").reverse().join("/") : "Hằng ngày", activity.time, activity.title].join(" · ")
            : activity.title || "Nội dung chăm sóc trong kế hoạch";
        activitySelect.add(new Option(label, String(index)));
    });
    activitySelect.addEventListener("change", () => {
        applyActivity.disabled = activitySelect.value === "";
        status.textContent = "";
    });
    applyActivity.addEventListener("click", () => {
        const activity = activities[activitySelect.value];
        if (!activity) return;

        const date = activity.date || at.value.slice(0, 10);
        const scheduled = activity.time && date ? date + "T" + activity.time : "";
        const fields = [[title, activity.title], [description, activity.description], [at, scheduled]];
        const available = fields.filter(([field, value]) => value && (field.maxLength < 0 || value.length <= field.maxLength));
        const replacing = available.some(([field, value]) => field.value.trim() && field.value !== value);
        if (replacing && !window.confirm("Thay nội dung đang nhập bằng nội dung đã chọn từ kế hoạch?")) return;

        available.forEach(([field, value]) => { field.value = value; });
        if (scheduled) at.dispatchEvent(new Event("input"));
        if (activity.time) {
            status.textContent = scheduled
                ? "Đã điền công việc theo khung giờ đã chọn."
                : "Đã điền tên công việc. Chọn ngày thực hiện vào lúc " + activity.time + ".";
            return;
        }
        const tooLong = fields.some(([field, value]) => field.maxLength >= 0 && value.length > field.maxLength);
        if (tooLong) {
            status.textContent = "Nội dung vượt giới hạn được giữ trong mục Hoạt động trong kế hoạch để bạn đối chiếu và rút gọn.";
        } else {
            status.textContent = activity.description
                ? "Đã điền nội dung từ kế hoạch."
                : "Hoạt động này chỉ có tên. Bạn có thể bổ sung hướng dẫn nếu cần.";
        }
    });
}
