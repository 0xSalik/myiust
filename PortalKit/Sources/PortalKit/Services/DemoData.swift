#if DEBUG
import Foundation

/// Completely fictional data for the demo and previews. No real student,
/// receipt, course registration, or portal response is reproduced here.
public enum DemoData {
    public static let student = StudentProfile(
        name: "Preview Student",
        parentage: "Preview Parent",
        registrationNumber: "PREVIEW-0001",
        rollNumber: "PREVIEW-ROLL-01",
        programme: "B.Tech Computer Science",
        batch: "2023",
        semester: "5",
        email: "preview@example.invalid",
        phone: "+91 90000 00000",
        dateOfBirth: "01 Jan 2005",
        address: "Preview Address",
        abcID: "PREVIEW-ABC-0001"
    )

    public static let courses: [Course] = [
        Course(id: "demo-arabic", name: "Arabic Communication Skills"),
        Course(id: "demo-os", name: "Operating System"),
        Course(id: "demo-cn", name: "Computer Networks"),
        Course(id: "demo-python", name: "Python Programming"),
        Course(id: "demo-mp", name: "Microprocessors, Peripherals and Interfacing"),
        Course(id: "demo-prob", name: "Probability and Statistics"),
        Course(id: "demo-oslab", name: "Operating System Lab"),
        Course(id: "demo-cnlab", name: "Computer Networks Lab"),
        Course(id: "demo-pylab", name: "Python Programming Lab"),
        Course(id: "demo-mplab", name: "Microprocessors, Peripherals and Interfacing Lab")
    ]

    public static let attendance: AttendanceOverview = {
        let rows: [(String, Int, Int, [Int])] = [
            ("Arabic Communication Skills", 14, 20, [0, 2, 3, 5, 2, 2]),
            ("Operating System", 18, 21, [0, 3, 4, 5, 4, 2]),
            ("Computer Networks", 15, 21, [0, 3, 3, 4, 3, 2]),
            ("Python Programming", 20, 22, [0, 4, 4, 5, 5, 2]),
            ("Microprocessors, Peripherals and Interfacing", 12, 18, [0, 2, 3, 3, 2, 2]),
            ("Probability and Statistics", 19, 21, [0, 3, 4, 5, 5, 2]),
            ("Operating System Lab", 9, 10, [0, 2, 2, 2, 2, 1]),
            ("Computer Networks Lab", 8, 10, [0, 2, 2, 2, 1, 1]),
            ("Python Programming Lab", 10, 10, [0, 2, 2, 2, 2, 2]),
            ("Microprocessors, Peripherals and Interfacing Lab", 7, 10, [0, 1, 2, 2, 1, 1])
        ]
        let months = ["AUG", "SEP", "OCT", "NOV", "DEC", "JAN"]
        let snapshots = zip(courses, rows).map { course, row in
            AttendanceSnapshot(
                courseId: course.id,
                courseName: course.name,
                session: "AUTUMN-2026",
                months: zip(months, row.3).map { AttendanceMonth(month: $0, attended: $1) },
                attended: row.1,
                held: row.2,
                percentage: Double(row.1) / Double(row.2) * 100,
                status: Double(row.1) / Double(row.2) * 100 >= 75 ? "Clear" : "Shortage",
                requiredPercentage: 75
            )
        }
        return AttendanceOverview(courses: snapshots, requiredPercentage: 75)
    }()

    public static let registration: RegistrationSnapshot = {
        let registered = [
            ("DEMO-CSE-310", "Operating System", 3.0, "Regular"),
            ("DEMO-CSE-311", "Computer Networks", 3.0, "Regular"),
            ("DEMO-CSE-312", "Python Programming", 3.0, "Regular"),
            ("DEMO-CSE-313", "Microprocessors, Peripherals and Interfacing", 3.0, "Regular"),
            ("DEMO-CSE-314", "Probability and Statistics", 3.0, "Regular"),
            ("DEMO-CSE-315", "Operating System Lab", 1.0, "Regular"),
            ("DEMO-CSE-316", "Computer Networks Lab", 1.0, "Regular"),
            ("DEMO-CSE-317", "Python Programming Lab", 1.0, "Regular"),
            ("DEMO-CSE-318", "Microprocessors, Peripherals and Interfacing Lab", 1.0, "Regular"),
            ("DEMO-ARB-022", "Arabic Communication Skills", 2.0, "Regular")
        ].map { RegisteredCourse(code: $0.0, title: $0.1, semester: "5", credits: $0.2, kind: $0.3) }
        return RegistrationSnapshot(
            session: "AUTUMN-2026",
            registrationNumber: student.registrationNumber,
            name: student.name,
            parentage: student.parentage,
            programme: student.programme,
            batch: student.batch,
            rollNumber: student.rollNumber,
            courses: registered
        )
    }()

    public static let results: ResultsSnapshot = {
        let semester1 = SemesterResult(
            number: 1,
            programme: "B.Tech Computer Science",
            batch: "2023",
            session: "AUTUMN-2024",
            notification: "136 of 2025",
            declarationDate: "20-03-2025",
            sgpa: 8.56,
            percentageText: "n/a",
            courses: [
                fakeCourse("DEMO-MTH-101", "Calculus for Engineers", 4, "O", 98, [("Mid Term", 30), ("End Term", 48), ("Assignment", 20)]),
                fakeCourse("DEMO-PHY-102", "Engineering Physics", 4, "C", 87, [("Practical", 22), ("Mid Term", 22), ("End Term", 25), ("Assignment", 18)]),
                fakeCourse("DEMO-CHM-103", "Engineering Chemistry", 4, "B", 99, [("Practical", 21), ("Mid Term", 24), ("End Term", 38), ("Assignment", 16)]),
                fakeCourse("DEMO-CIV-104", "Introduction to Environmental Science", 0, "A", 82, [("Mid Term", 30), ("End Term", 34), ("Assignment", 18)]),
                fakeCourse("DEMO-MEC-105", "Engineering Visualization", 3, "A", 87, [("Mid Term", 24), ("End Term", 43), ("Assignment", 20)])
            ]
        )
        let semester2 = SemesterResult(
            number: 2,
            programme: "B.Tech Computer Science",
            batch: "2023",
            session: "SPRING-2025",
            notification: "214 of 2025",
            declarationDate: "08-07-2025",
            sgpa: 8.84,
            percentageText: "n/a",
            courses: [
                fakeCourse("DEMO-CSE-201", "Data Structures", 4, "A+", 91, [("Mid Term", 28), ("End Term", 45), ("Assignment", 18)]),
                fakeCourse("DEMO-CSE-202", "Discrete Mathematics", 3, "A", 86, [("Mid Term", 25), ("End Term", 42), ("Assignment", 19)]),
                fakeCourse("DEMO-CSE-203", "Digital Logic Design", 4, "A", 88, [("Mid Term", 27), ("End Term", 43), ("Assignment", 18)]),
                fakeCourse("DEMO-CSE-204L", "Data Structures Lab", 1, "O", 95, [("Practical", 48), ("Viva", 47)]),
                fakeCourse("DEMO-HUM-205", "Communication Skills", 2, "A+", 92, [("Mid Term", 28), ("End Term", 45), ("Assignment", 19)])
            ]
        )
        let semester3 = SemesterResult(
            number: 3,
            programme: "B.Tech Computer Science",
            batch: "2023",
            session: "AUTUMN-2025",
            notification: "57 of 2026",
            declarationDate: "19-02-2026",
            sgpa: 8.21,
            percentageText: "n/a",
            courses: [
                fakeCourse("DEMO-CSE-301", "Database Systems", 4, "A", 84, [("Mid Term", 26), ("End Term", 40), ("Assignment", 18)]),
                fakeCourse("DEMO-CSE-302", "Computer Organization", 4, "B+", 79, [("Mid Term", 24), ("End Term", 38), ("Assignment", 17)]),
                fakeCourse("DEMO-CSE-303", "Theory of Computation", 3, "A", 85, [("Mid Term", 25), ("End Term", 42), ("Assignment", 18)]),
                fakeCourse("DEMO-CSE-304L", "Database Systems Lab", 1, "A+", 93, [("Practical", 47), ("Viva", 46)]),
                fakeCourse("DEMO-CSE-305L", "Computer Organization Lab", 1, "A", 88, [("Practical", 45), ("Viva", 43)])
            ]
        )
        let semester4 = SemesterResult(
            number: 4,
            programme: "B.Tech Computer Science",
            batch: "2023",
            session: "SPRING-2026",
            notification: "128 of 2026",
            declarationDate: "07-07-2026",
            sgpa: 8.63,
            percentageText: "n/a",
            courses: [
                fakeCourse("DEMO-CSE-401", "Design and Analysis of Algorithms", 4, "A+", 90, [("Mid Term", 28), ("End Term", 44), ("Assignment", 18)]),
                fakeCourse("DEMO-CSE-402", "Software Engineering", 3, "A", 86, [("Mid Term", 26), ("End Term", 41), ("Assignment", 19)]),
                fakeCourse("DEMO-CSE-403", "Web Technologies", 3, "A+", 94, [("Mid Term", 29), ("End Term", 46), ("Assignment", 19)]),
                fakeCourse("DEMO-CSE-404L", "Algorithms Lab", 1, "O", 97, [("Practical", 49), ("Viva", 48)]),
                fakeCourse("DEMO-CSE-405L", "Web Technologies Lab", 1, "A+", 92, [("Practical", 46), ("Viva", 46)])
            ]
        )
        return ResultsSnapshot(semesters: [semester1, semester2, semester3, semester4])
    }()

    public static let fees = FeeStatement(
        balanceText: "No Dues Pending",
        isClear: true,
        receipts: [
            FeeReceipt(receiptNumber: "SAMPLE-RCPT-001", type: "FEE", amount: 31_000, amountText: "100", date: "14-08-2026", status: "Paid", printFieldName: "demo-print-1"),
            FeeReceipt(receiptNumber: "SAMPLE-RCPT-002", type: "TRP", amount: 10_800, amountText: "200", date: "01-08-2026", status: "Paid", printFieldName: "demo-print-2"),
            FeeReceipt(receiptNumber: "SAMPLE-RCPT-003", type: "EXM", amount: 300, amountText: "300", date: "09-06-2026", status: "Paid", printFieldName: "demo-print-3"),
            FeeReceipt(receiptNumber: "SAMPLE-RCPT-004", type: "FEE", amount: 31_000, amountText: "100", date: "04-03-2026", status: "Paid", printFieldName: "demo-print-4")
        ]
    )

    public static let receiptDetail = ReceiptDetail(
        receiptNumber: "SAMPLE-RCPT-001",
        registrationNumber: student.registrationNumber,
        name: student.name,
        parentage: student.parentage,
        batch: student.batch,
        programme: student.programme,
        contact: student.phone ?? "",
        dated: "14-08-2026",
        depositedAmount: "100",
        depositedDate: "15-08-2026",
        transactionNumber: "SAMPLE-TXN-0001",
        bankReferenceNumber: "SAMPLE-TXN-0001",
        paymentMode: "ONLINE",
        paymentStatus: "Paid",
        accountNumber: "SAMPLE-ACCOUNT-0001"
    )

    public static let captchaHint = "DEMO"

    public static let loginURL = URL(string: "https://studentservice.iust.ac.in/Account/Login")!

    /// A tiny valid PNG. The demo UI replaces this with a labelled placeholder,
    /// so no attempt is made to present a fake captcha as a real one.
    public static let placeholderImageData = Data(base64Encoded:
        "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAusB9Y9Z1i8AAAAASUVORK5CYII="
    ) ?? Data()

    public static func loginChallenge() -> LoginChallenge {
        LoginChallenge(
            pageState: PageState(pageURL: loginURL),
            pageURL: loginURL,
            formActionURL: loginURL,
            captchaImageData: placeholderImageData,
            captchaImageContentType: "image/png",
            captchaFieldName: "demo-capcha",
            registrationFieldName: "demo-registration",
            passwordFieldName: "demo-password",
            rememberFieldName: nil,
            submitName: "demo-submit",
            submitValue: "Log in"
        )
    }

    public static func captchaChallenge(purpose: CaptchaPurpose) -> CaptchaChallenge {
        CaptchaChallenge(
            purpose: purpose,
            pageState: PageState(pageURL: loginURL),
            pageURL: loginURL,
            formActionURL: loginURL,
            imageData: placeholderImageData,
            imageContentType: "image/png",
            fieldName: "demo-capcha",
            submitName: "demo-submit",
            submitValue: "Get Details",
            contextLabel: purpose.title
        )
    }

    public static let genericTables = [
        PortalTable(
            id: "demo-awards",
            caption: "Internal Awards",
            headers: ["Semester", "Award", "Session", "Status"],
            rows: [["5", "Merit Certificate", "AUTUMN-2026", "Published"]]
        )
    ]

    /// The month filters the demo attendance page offers.
    public static let attendanceMonths: [AttendanceMonthOption] = [
        "August", "September", "October", "November", "December", "January"
    ].enumerated().map { index, label in
        AttendanceMonthOption(label: label, field: "ctl00$cphMain$dlMonth$ctl0\(index)$chkMonth")
    }

    /// Fictional day-by-day attendance for one course and month.
    public static let dailyAttendance: AttendanceDaily = {
        let month = 11
        let raw: [(Int, String)] = [(9, "2"), (10, "1"), (11, "2"), (13, "1")]
        let days = raw.map { day, value -> AttendanceDay in
            let date = AttendanceCalendar.date(day: day, month: month, session: "AUTUMN-2026")
            return AttendanceDay(
                day: day,
                value: value,
                weekday: date.map { AttendanceCalendar.weekdayName(for: $0) },
                date: date
            )
        }
        return AttendanceDaily(
            courseId: "demo-os",
            courseName: "Operating System",
            session: "AUTUMN-2026",
            month: "November",
            monthNumber: month,
            days: days,
            total: 6,
            rollNumber: student.rollNumber
        )
    }()

    /// Fictional native page for a portal service that is not modelled with a
    /// dedicated screen. It shows the shape the app renders: notices, values,
    /// a grid, editable controls and one action.
    public static func servicePage(route: String) -> PortalPage {
        // A form that asks for a portal code, so the human captcha flow is
        // exercised in demo mode too.
        if route.lowercased().contains("grievance") {
            return PortalPage(
                route: route,
                heading: "Compose Grievance",
                content: ["Describe the issue clearly. The portal asks for a code before it accepts a grievance."],
                fields: [PortalField(id: "demo-reg", label: "Registration No", value: student.registrationNumber)],
                controls: [
                    PortalControl(id: "demo-grievance", name: "ctl00$cphMain$txtGrievance", label: "Grievance", kind: .textarea, value: ""),
                    PortalControl(id: "demo-capcha", name: "ctl00$cphMain$txtcaptcha", label: "Enter the code shown in the image", kind: .captcha, value: "", isRequired: true, maxLength: 5)
                ],
                actions: [PortalAction(id: "demo-submit", name: "ctl00$cphMain$btnSubmit", value: "Submit", label: "Submit", isPrimary: true)],
                captchaImageURL: "https://studentservice.iust.ac.in/Services/capcha.aspx",
                hiddenFields: ["__VIEWSTATE": "demo"]
            )
        }
        // A page that is only instructions and documents.
        if route.lowercased().contains("aid") {
            return PortalPage(
                route: route,
                heading: "Student Aid Fund Application",
                content: [
                    "Read the Student Aid Fund guidelines before filling the application form.",
                    "Submit the printed application form and supporting documents to your Department."
                ],
                actions: [PortalAction(id: "demo-proceed", name: "ctl00$cphMain$btnProced", value: "Proceed", label: "Proceed", isPrimary: true)],
                links: [PortalLink(title: "Student Aid Fund Guidelines", url: "https://studentservice.iust.ac.in/Services/Downloads/SAFGuidlines.pdf", isDocument: true)]
            )
        }
        return PortalPage(
            route: route,
            heading: "Transport Application",
            notices: ["Demo mode. This form is fictional and is never sent to the portal."],
            content: ["Choose the route you want to travel on. The portal confirms the allotment separately."],
            fields: [
                PortalField(id: "demo-name", label: "Name", value: student.name),
                PortalField(id: "demo-registration", label: "Registration No", value: student.registrationNumber),
                PortalField(id: "demo-semester", label: "Semester", value: student.semester)
            ],
            tables: [
                PortalTable(
                    id: "demo-routes",
                    caption: "Available Routes",
                    headers: ["Route", "From", "To", "Timing"],
                    rows: [
                        ["R1", "Sample City", "IUST Campus", "07:30"],
                        ["R2", "Sample City", "IUST Campus", "08:15"]
                    ]
                )
            ],
            controls: [
                PortalControl(
                    id: "demo-route",
                    name: "ctl00$cphMain$ddlRoute",
                    label: "Route",
                    kind: .select,
                    value: "R1",
                    options: [
                        PortalOption(value: "R1", label: "R1", isSelected: true),
                        PortalOption(value: "R2", label: "R2", isSelected: false)
                    ],
                    isRequired: true
                ),
                PortalControl(
                    id: "demo-stop",
                    name: "ctl00$cphMain$txtStop",
                    label: "Stop",
                    kind: .text,
                    value: ""
                ),
                PortalControl(
                    id: "demo-consent",
                    name: "ctl00$cphMain$chkConsent",
                    label: "I agree to the transport rules",
                    kind: .checkbox,
                    value: ""
                )
            ],
            actions: [
                PortalAction(
                    id: "demo-submit",
                    name: "ctl00$cphMain$btnSubmit",
                    value: "Submit",
                    label: "Submit",
                    isPrimary: true
                )
            ],
            links: [PortalLink(title: "Transport rules", url: "https://studentservice.iust.ac.in/Services/Downloads/TransportRules.pdf", isDocument: true)],
            hiddenFields: ["__VIEWSTATE": "demo", "__EVENTVALIDATION": "demo"]
        )
    }

    private static func fakeCourse(
        _ code: String,
        _ title: String,
        _ credits: Double,
        _ grade: String,
        _ marks: Double,
        _ components: [(String, Double)]
    ) -> CourseResult {
        CourseResult(
            courseId: code,
            courseCode: code,
            title: title,
            credits: credits,
            grade: grade,
            marks: marks,
            components: components.map { GradeComponent(name: $0.0, marks: $0.1) }
        )
    }
}

#endif
