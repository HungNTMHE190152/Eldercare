-- Gives the four care services a Vietnamese name and a short description, so every page
-- (home page, stay request form, stay record, care plan) shows the same wording from the database.
-- Safe to run more than once: each row is matched by its old English name or its new name.
--   sqlcmd -S localhost,1433 -E -C -b -d ElderCareDB_V3_Simple -f 65001 -i scripts/service-names-vi.sql

UPDATE s
SET ServiceName = v.Name, Description = v.Description
FROM dbo.Services s
JOIN (VALUES
    (N'Basic Daily Care', N'Hỗ trợ sinh hoạt hằng ngày',
     N'Hỗ trợ vệ sinh cá nhân, ăn uống, đi lại và nhắc giờ sinh hoạt mỗi ngày.'),
    (N'Nursing Care', N'Chăm sóc điều dưỡng',
     N'Điều dưỡng theo dõi chỉ số sức khỏe, cho uống thuốc đúng giờ theo đơn bác sĩ.'),
    (N'Physical Rehabilitation', N'Hỗ trợ phục hồi thể chất',
     N'Bài tập vận động nhẹ theo kế hoạch để duy trì sức khỏe và khả năng đi lại.'),
    (N'Special Nutrition', N'Dinh dưỡng theo nhu cầu',
     N'Thực đơn riêng theo bệnh lý như ăn nhạt, ăn mềm hoặc ít đường.')
) AS v(OldName, Name, Description)
    ON s.ServiceName IN (v.OldName, v.Name);

SELECT ServiceID, ServiceName, MonthlyPrice, Description FROM dbo.Services ORDER BY ServiceID;
