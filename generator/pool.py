"""Text for made-up contracts.

{t:Fees}        a use of the defined term "Fees"
{c:pay.due}     a reference to the clause with that name, written as "clause 3.1"
{n:30|45|60}    one of several values; an edit can change it to another one

"other" holds reworded versions, "rewritten" holds versions with the same purpose in mostly different words.
"""

DEFINITIONS = {
    "Fees": [
        "the amounts listed in Schedule A.",
        "the amounts listed in Schedule A, less any discount chosen by the {t:Client}.",
        "the amounts listed in Schedule A together with all travel costs.",
    ],
    "Client": [
        "the company named as the client at the start of this agreement.",
        "the company named as the client at the start of this agreement and every company in its group.",
    ],
    "Supplier": [
        "the company named as the supplier at the start of this agreement.",
        "the company named as the supplier at the start of this agreement and its subcontractors.",
    ],
    "Services": [
        "the design work described in Schedule B.",
        "the design and printing work described in Schedule B.",
        "the design work described in Schedule B and any other work requested by the {t:Client}.",
    ],
    "Late Amount": [
        "any part of the {t:Fees} that is not paid within {n:30|45|60} days after the date of an invoice.",
        "any part of the {t:Fees} that is still open on the due date shown on the invoice.",
    ],
    "Materials": [
        "all drawings, files and samples made while providing the {t:Services}.",
        "all final drawings and files delivered as part of the {t:Services}, but not drafts.",
    ],
    "Working Day": [
        "a day other than a Saturday, a Sunday or a public holiday at the place of the {t:Supplier}.",
        "a day other than a Sunday or a public holiday at the place of the {t:Client}.",
    ],
    "Confidential Information": [
        "business information that one party gives to the other and that is marked as secret.",
        "any information, marked or not, that one party receives from the other.",
    ],
    "Liability Cap": [
        "the {t:Fees} paid during the {n:12|6|24} months before the event that caused the loss.",
        "twice the {t:Fees} paid during the twelve months before the event that caused the loss.",
    ],
    "Acceptance Date": [
        "the day on which the {t:Client} confirms in writing that a delivery is complete.",
        "the tenth {t:Working Day} after a delivery, unless the {t:Client} has reported a defect.",
    ],
    "Key People": [
        "the persons listed in Schedule B under the heading for staff.",
        "the project lead and one other designer chosen by the {t:Supplier}.",
    ],
    "Change Request": [
        "a written description of a change to the {t:Services} with its effect on time and price.",
        "any written message in which either party asks for a change to the {t:Services}.",
    ],
    "Warranty Period": [
        "the {n:6|3|12} months that follow the {t:Acceptance Date}.",
        "the period from the {t:Acceptance Date} until the last invoice is paid.",
    ],
}

# Section name, heading, and clauses: name -> (text, {"other": [...], "rewritten": [...]})
SECTIONS = [
    (
        "work",
        "Services",
        {
            "work.care": (
                "The {t:Supplier} will provide the {t:Services} with reasonable care and skill, using suitable staff.",
                {
                    "other": [
                        "The {t:Supplier} will provide the {t:Services} with reasonable care, using its own staff."
                    ]
                },
            ),
            "work.plan": (
                "Before work starts, the {t:Supplier} will send a project plan with dates for each delivery.",
                {
                    "rewritten": [
                        "A schedule showing every delivery date must reach the {t:Client} before any work begins."
                    ]
                },
            ),
            "work.access": (
                "The {t:Client} will give the {t:Supplier} access to its premises when this is needed for the "
                "{t:Services}.",
                {
                    "other": [
                        "The {t:Client} may give the {t:Supplier} access to its premises when this is needed for the "
                        "{t:Services}."
                    ]
                },
            ),
            "work.report": (
                "The {t:Supplier} will report progress every {n:two|three|four} weeks and name any risk of delay.",
                {},
            ),
            "work.delay": (
                "If a delivery is late, the {t:Supplier} will say why and give a new date within {n:3|5|10} days.",
                {"other": ["If a delivery is late, the {t:Supplier} will give a new date within a reasonable time."]},
            ),
            "work.standards": (
                "All deliveries must follow the brand guidelines that the {t:Client} supplied before the start.",
                {},
            ),
            "work.tools": (
                "Software and equipment needed for the work are provided by the {t:Supplier} at its own cost.",
                {
                    "other": [
                        "Software and equipment needed for the work are provided by the {t:Client} at its own cost."
                    ]
                },
            ),
        },
    ),
    (
        "pay",
        "Fees and payment",
        {
            "pay.due": (
                "The {t:Client} will pay the {t:Fees} within {n:30|45|60|14} days of the date of each invoice.",
                {},
            ),
            "pay.interest": (
                "Interest of {n:1|2|3} percent per month applies to each {t:Late Amount} until it is paid in full.",
                {
                    "rewritten": [
                        "Where a {t:Late Amount} remains open, it grows by an extra charge for every month of delay."
                    ]
                },
            ),
            "pay.invoice": (
                "Invoices are sent by email at the end of each month and list the hours worked on every task.",
                {"other": ["Invoices are sent by email at the end of each quarter and list the work done."]},
            ),
            "pay.dispute": (
                "If the {t:Client} disagrees with an invoice, it must say so within {n:10|15|20} days, pay the part "
                "that is not in dispute, and follow {c:argue.talk}.",
                {},
            ),
            "pay.pause": (
                "The {t:Supplier} may pause the {t:Services} while a {t:Late Amount} is open, after giving notice under "
                "{c:gen.notice}.",
                {},
            ),
            "pay.tax": (
                "All prices are shown without sales tax, which is added where the law requires it.",
                {"other": ["All prices include sales tax where the law requires it."]},
            ),
            "pay.expenses": (
                "Travel costs are paid back only when the {t:Client} approved them in advance and in writing.",
                {"other": ["Travel costs are always paid back when receipts are attached to the invoice."]},
            ),
            "pay.increase": (
                "Prices stay the same for {n:12|18|24} months and may then rise by the official inflation rate, except "
                "where {c:change.price} applies.",
                {},
            ),
            "pay.setoff": (
                "Neither party may keep back money because of a claim that comes from another contract.",
                {},
            ),
        },
    ),
    (
        "end",
        "Ending the agreement",
        {
            "end.notice": (
                "Either party may end this agreement by giving the other party {n:30|60|90} days of written notice.",
                {
                    "rewritten": [
                        "This agreement runs for a fixed period and cannot be cancelled early by one side alone."
                    ]
                },
            ),
            "end.early": ("If the {t:Client} ends this agreement early, {c:after.pay} still applies.", {}),
            "end.breach": (
                "A party may end this agreement at once if the other party seriously breaks it and does not repair the "
                "problem within {n:20|14|7} days.",
                {},
            ),
            "end.insolvent": (
                "This agreement ends automatically when one of the parties becomes insolvent or stops trading.",
                {"other": ["Either party may end this agreement when the other becomes insolvent or stops trading."]},
            ),
            "end.survive": (
                "The duties in {c:secret.keep}, {c:own.transfer} and {c:risk.cap} continue after this agreement has ended.",
                {},
            ),
            "end.pause": (
                "A pause of the project that lasts longer than {n:three|four|six} months counts as an end under "
                "{c:end.notice}.",
                {},
            ),
        },
    ),
    (
        "after",
        "After the end",
        {
            "after.pay": (
                "The {t:Client} will pay for all work that was completed before the end date of this agreement.",
                {},
            ),
            "after.handover": (
                "The {t:Supplier} will help with the handover to a new provider for up to {n:10|20|40} hours, which are "
                "charged under {c:change.price}.",
                {},
            ),
            "after.return": (
                "The {t:Supplier} will return all documents and {t:Materials} to the {t:Client} within {n:5|10|15} days.",
                {},
            ),
            "after.delete": (
                "Each party will delete the {t:Confidential Information} of the other and confirm this in writing.",
                {
                    "other": [
                        "Each party may keep one copy of the {t:Confidential Information} of the other for its records."
                    ]
                },
            ),
        },
    ),
    (
        "change",
        "Changes to the work",
        {
            "change.ask": (
                "Either party can propose a change by sending a {t:Change Request} to the contact person of the other.",
                {},
            ),
            "change.answer": (
                "The {t:Supplier} will answer each {t:Change Request} within {n:5|7|10} days, as described in "
                "{c:change.ask}.",
                {},
            ),
            "change.start": (
                "Work on a {t:Change Request} starts only after both parties have signed it.",
                {"other": ["Work on a {t:Change Request} may start as soon as the {t:Supplier} has received it."]},
            ),
            "change.price": ("A change that needs more hours is charged at the hourly rates in Schedule A.", {}),
        },
    ),
    (
        "staff",
        "People",
        {
            "staff.key": (
                "The {t:Supplier} will not replace the {t:Key People} without the consent of the {t:Client}.",
                {"other": ["The {t:Supplier} may replace the {t:Key People} after informing the {t:Client}."]},
            ),
            "staff.hire": (
                "Neither party will hire employees of the other during the project and for {n:12|6|18} months after it.",
                {},
            ),
            "staff.rules": ("Visitors follow the house rules and wear a badge that can be seen at all times.", {}),
            "staff.contact": (
                "Each party names one contact person who can take decisions about daily questions.",
                {"rewritten": ["Daily questions go to a project office, whose members are listed in an email."]},
            ),
        },
    ),
    (
        "own",
        "Ownership",
        {
            "own.transfer": (
                "The rights in the {t:Materials} pass to the {t:Client} when the {t:Fees} have been paid in full.",
                {"other": ["The rights in the {t:Materials} pass to the {t:Client} on delivery."]},
            ),
            "own.tools": (
                "Methods and templates that existed before the project stay the property of the {t:Supplier}.",
                {},
            ),
            "own.show": (
                "The {t:Supplier} may show the {t:Materials} in its portfolio after the {t:Client} has published them.",
                {"other": ["The {t:Supplier} must not show the {t:Materials} in its portfolio."]},
            ),
            "own.third": (
                "The {t:Supplier} confirms that the {t:Materials} do not copy the work of any third-party designer.",
                {},
            ),
            "own.licence": (
                "Until the transfer under {c:own.transfer}, the {t:Client} may use drafts for internal tests only.",
                {},
            ),
        },
    ),
    (
        "accept",
        "Delivery and acceptance",
        {
            "accept.check": (
                "The {t:Client} will check each delivery within {n:10|15|20} days and list any defects in writing.",
                {},
            ),
            "accept.fix": (
                "The {t:Supplier} will repair defects reported under {c:accept.check} free of charge.",
                {"other": ["The {t:Supplier} will repair defects reported under {c:accept.check} at its hourly rate."]},
            ),
            "accept.silent": (
                "A delivery counts as accepted when it is put into daily use, even without a written statement.",
                {},
            ),
            "accept.warranty": (
                "Defects that appear during the {t:Warranty Period} are repaired without extra cost, even after the check in "
                "{c:accept.check}.",
                {},
            ),
            "accept.retry": (
                "After {n:two|three} failed repairs under {c:accept.fix} the {t:Client} can ask for a lower price.",
                {},
            ),
        },
    ),
    (
        "secret",
        "Confidentiality",
        {
            "secret.keep": (
                "Each party will protect the {t:Confidential Information} of the other and use it only for this project.",
                {},
            ),
            "secret.staff": (
                "It may be shared with employees who need it and who accept the duty in {c:secret.keep}.",
                {},
            ),
            "secret.time": (
                "The duty of secrecy lasts for {n:three|five|ten} years after the last delivery.",
                {"other": ["The duty of secrecy has no time limit."]},
            ),
            "secret.public": ("Information that is already public, or that a court asks for, is not covered.", {}),
        },
    ),
    (
        "risk",
        "Liability",
        {
            "risk.cap": ("The total liability of the {t:Supplier} is limited to the {t:Liability Cap}.", {}),
            "risk.never": (
                "The limit in {c:risk.cap} does not apply to deliberate misconduct by either party.",
                {"other": ["The limit in {c:risk.cap} applies in every case, including deliberate misconduct."]},
            ),
            "risk.indirect": (
                "Neither party is liable for lost profit or other indirect loss.",
                {"other": ["The {t:Supplier} is liable for lost profit and other indirect loss."]},
            ),
            "risk.claims": (
                "Claims must be raised within {n:12|6|24} months after the damage was discovered, with a notice under "
                "{c:gen.notice}.",
                {},
            ),
            "risk.force": (
                "A party is not responsible for a delay caused by events outside its control, such as a flood or strike.",
                {
                    "rewritten": [
                        "When a storm, flood or strike stops the work, all dates move by the length of the "
                        "interruption."
                    ]
                },
            ),
        },
    ),
    (
        "cover",
        "Insurance",
        {
            "cover.hold": (
                "The {t:Supplier} will hold business insurance of at least {n:500,000|250,000|1,000,000} euros.",
                {},
            ),
            "cover.proof": (
                "Proof of the policy named in {c:cover.hold} is sent to the {t:Client} once a year on request.",
                {},
            ),
            "cover.gap": ("If the cover ends for any reason, the other party must be told within one week.", {}),
        },
    ),
    (
        "argue",
        "Disagreements",
        {
            "argue.talk": (
                "The parties will first try to settle a disagreement in a meeting between their managers.",
                {},
            ),
            "argue.mediate": (
                "If the meeting under {c:argue.talk} fails, they will ask a neutral mediator to help.",
                {},
            ),
            "argue.court": (
                "After {n:30|45|60} days without a solution, either party can go to the court at the seat of the "
                "{t:Supplier}.",
                {
                    "other": [
                        "After {n:30|45|60} days without a solution, either party can go to the court at the seat of "
                        "the {t:Client}."
                    ]
                },
            ),
            "argue.work": (
                "The {t:Services} continue while a disagreement is being settled under {c:argue.talk} or {c:argue.mediate}.",
                {},
            ),
        },
    ),
    (
        "gen",
        "General",
        {
            "gen.notice": (
                "Notices must be in writing and count as received {n:two|three|five} days after they were sent.",
                {},
            ),
            "gen.whole": (
                "This agreement and its schedules contain everything the parties agreed and replace earlier drafts.",
                {},
            ),
            "gen.amend": (
                "Changes to this agreement are valid only when both parties have signed them.",
                {"other": ["Changes to this agreement can also be agreed by email."]},
            ),
            "gen.assign": (
                "Neither party may pass this agreement to someone else without a consent that follows {c:gen.amend}.",
                {},
            ),
            "gen.part": ("If one clause is not valid, the rest of this agreement stays in force.", {}),
            "gen.law": (
                "The law of the country where the {t:Supplier} is registered applies.",
                {"other": ["The law of the country where the {t:Client} is registered applies."]},
            ),
            "gen.copies": ("This agreement is signed in two copies, and each party keeps one of them.", {}),
        },
    ),
]

# Clauses that never start in a contract. Edits insert them.
EXTRA = {
    "extra.audit": "The {t:Client} may inspect the project records of the {t:Supplier} once a year.",
    "extra.press": "Press releases about the project need the approval of both parties before they go out.",
    "extra.green": "Printed samples are made on recycled paper wherever this is technically possible.",
    "extra.bonus": "A bonus of {n:5|10} percent is paid when the final delivery arrives before the agreed date.",
    "extra.penalty": "For every week of delay the {t:Supplier} owes {n:2|4} percent of the price of that delivery.",
    "extra.backup": "Daily backups of all project files are kept in a second building.",
    "extra.exclusive": "The {t:Supplier} will not work for a direct competitor of the {t:Client} during the project.",
    "extra.language": "All documents are written in English, and a translation has no legal effect.",
    "extra.meeting": "A video meeting takes place every Monday, and the minutes are shared on the same day.",
    "extra.minimum": "The {t:Client} will order at least {n:40|80|100} hours of work in each quarter.",
    "extra.photo": "Photographs taken at the premises may be used only inside the project team.",
    "extra.parking": "Parking and meals on site are free for everyone who works on the project.",
}

EXTRA_SECTION = ("extra", "Site rules", ["extra.photo", "extra.parking", "extra.green"])

SCHEDULE_A = [
    "Concept phase: {n:4,000|4,500|5,200} euros.",
    "Design phase: {n:9,500|11,000|12,400} euros.",
    "Hourly rate for changes: {n:85|95|110} euros.",
]
SCHEDULE_B = [
    "Logo, colours and typefaces for the new product line.",
    "Packaging for {n:six|eight|twelve} products, ready for printing.",
    "Staff: one project lead and two designers.",
]

CLIENTS = ["Northfield Tea Company", "Harbour Lane Books", "Juniper Bicycle Works", "Old Mill Bakery"]
SUPPLIERS = ["Bright Sparrow Studio", "Paper Lantern Design", "Studio Blue Heron", "Common Thread Design"]
