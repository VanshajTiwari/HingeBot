import os
import sys
from reportlab.lib.pagesizes import letter
from reportlab.lib import colors
from reportlab.platypus import (
    SimpleDocTemplate, Paragraph, Spacer, Table, TableStyle, PageBreak, KeepTogether, HRFlowable
)
from reportlab.lib.styles import getSampleStyleSheet, ParagraphStyle
from reportlab.lib.units import inch
from reportlab.pdfgen import canvas

class NumberedCanvas(canvas.Canvas):
    def __init__(self, *args, **kwargs):
        super().__init__(*args, **kwargs)
        self._saved_page_states = []

    def showPage(self):
        self._saved_page_states.append(dict(self.__dict__))
        self._startPage()

    def save(self):
        num_pages = len(self._saved_page_states)
        for state in self._saved_page_states:
            self.__dict__.update(state)
            self.draw_page_decorations(num_pages)
            super().showPage()
        super().save()

    def draw_page_decorations(self, page_count):
        self.saveState()
        self.setFont("Helvetica-Bold", 8)
        self.setFillColor(colors.HexColor("#7A8299"))

        # Running header (pages > 1)
        if self._pageNumber > 1:
            self.drawString(54, 750, "HingeBot (SmartDiscovery) — Architecture & Backend Specification")
            self.setStrokeColor(colors.HexColor("#E2E8F0"))
            self.setLineWidth(0.5)
            self.line(54, 742, 558, 742)

        # Running footer
        page_text = f"Page {self._pageNumber} of {page_count}"
        self.drawRightString(558, 36, page_text)
        self.drawString(54, 36, "CONFIDENTIAL — FOR TECHNICAL REVIEW ONLY")
        self.setStrokeColor(colors.HexColor("#E2E8F0"))
        self.setLineWidth(0.5)
        self.line(54, 48, 558, 48)

        self.restoreState()


def build_pdf(filename):
    doc = SimpleDocTemplate(
        filename,
        pagesize=letter,
        leftMargin=54,
        rightMargin=54,
        topMargin=54,
        bottomMargin=54
    )

    styles = getSampleStyleSheet()

    # Custom styles
    primary_color = colors.HexColor("#1E1035")
    accent_color = colors.HexColor("#7C3AED")
    dark_text = colors.HexColor("#0F172A")
    muted_text = colors.HexColor("#475569")
    bg_light = colors.HexColor("#F8FAFC")

    title_style = ParagraphStyle(
        'DocTitle',
        parent=styles['Normal'],
        fontName='Helvetica-Bold',
        fontSize=24,
        leading=28,
        textColor=primary_color,
        spaceAfter=6
    )

    subtitle_style = ParagraphStyle(
        'DocSubTitle',
        parent=styles['Normal'],
        fontName='Helvetica',
        fontSize=12,
        leading=16,
        textColor=accent_color,
        spaceAfter=15
    )

    h1_style = ParagraphStyle(
        'H1',
        parent=styles['Normal'],
        fontName='Helvetica-Bold',
        fontSize=15,
        leading=19,
        textColor=primary_color,
        spaceBefore=16,
        spaceAfter=8,
        keepWithNext=True
    )

    h2_style = ParagraphStyle(
        'H2',
        parent=styles['Normal'],
        fontName='Helvetica-Bold',
        fontSize=11,
        leading=15,
        textColor=accent_color,
        spaceBefore=10,
        spaceAfter=4,
        keepWithNext=True
    )

    body_style = ParagraphStyle(
        'Body',
        parent=styles['Normal'],
        fontName='Helvetica',
        fontSize=9.5,
        leading=13.5,
        textColor=dark_text,
        spaceAfter=6
    )

    bullet_style = ParagraphStyle(
        'Bullet',
        parent=body_style,
        leftIndent=12,
        spaceAfter=4
    )

    code_style = ParagraphStyle(
        'CodeBlock',
        parent=styles['Normal'],
        fontName='Courier',
        fontSize=8.5,
        leading=11,
        textColor=colors.HexColor("#0F172A"),
        backColor=colors.HexColor("#F1F5F9"),
        borderColor=colors.HexColor("#CBD5E1"),
        borderWidth=0.5,
        borderPadding=6,
        spaceBefore=4,
        spaceAfter=6,
        borderRadius=4
    )

    story = []

    # Title Banner
    story.append(Paragraph("HingeBot (SmartDiscovery)", title_style))
    story.append(Paragraph("Complete Technical Architecture & Backend Integration Specification Document", subtitle_style))
    story.append(HRFlowable(width="100%", thickness=1.5, color=accent_color, spaceAfter=12))

    # Executive Summary Card
    exec_summary_text = (
        "<b>Executive Summary:</b> HingeBot (SmartDiscovery) is a modular, production-grade Android Accessibility "
        "automation framework built for automated profile discovery and swiping on Hinge. Designed with an MVVM architecture, "
        "a deterministic finite state machine, a soft-keyboard suppression engine, and hardware-level touch gesture injection, "
        "HingeBot performs human-like 2-step profile likes (Heart selection → Send Like confirmation) without typing stray comments. "
        "It synchronizes real-time session telemetry with a Vercel-hosted REST backend dashboard."
    )
    story.append(Table([[Paragraph(exec_summary_text, body_style)]],
                       colWidths=[504],
                       style=[
                           ('BACKGROUND', (0,0), (-1,-1), colors.HexColor("#F1F5F9")),
                           ('BOX', (0,0), (-1,-1), 1, colors.HexColor("#CBD5E1")),
                           ('PADDING', (0,0), (-1,-1), 10),
                       ]))
    story.append(Spacer(1, 12))

    # Section 1: System Overview & Architecture
    story.append(Paragraph("1. High-Level Architecture & Layer Design", h1_style))
    story.append(Paragraph(
        "HingeBot follows clean architecture principles with distinct layer boundaries. No automation logic or "
        "Accessibility APIs bleed into the UI or ViewModel layers.", body_style
    ))

    arch_data = [
        [Paragraph("<b>Layer</b>", body_style), Paragraph("<b>Components</b>", body_style), Paragraph("<b>Responsibility</b>", body_style)],
        [Paragraph("<b>UI Layer</b>", body_style), Paragraph("MainActivity<br/>FloatingOverlayService", body_style), Paragraph("Provides control dashboard, strategy selector, and floating screen overlay widget.", body_style)],
        [Paragraph("<b>ViewModel Layer</b>", body_style), Paragraph("SessionViewModel", body_style), Paragraph("Bridges UI with background service via LiveData; holds timer and reactive state.", body_style)],
        [Paragraph("<b>State Machine</b>", body_style), Paragraph("AutomationStateMachine<br/>SequenceConfig", body_style), Paragraph("Deterministic owner of swipe sequence, strategy cycles, and safety action caps.", body_style)],
        [Paragraph("<b>Automation Engine</b>", body_style), Paragraph("HingeAutomationService<br/>RightSwipeExecutor<br/>LeftSwipeExecutor", body_style), Paragraph("Android AccessibilityService executing gestures, node detection, keyboard suppression, and clean-up.", body_style)],
        [Paragraph("<b>Repository Layer</b>", body_style), Paragraph("SessionRepository<br/>InMemoryEventLogger", body_style), Paragraph("SharedPreferences persistence for state, strategy, and thread-safe event history.", body_style)],
        [Paragraph("<b>Backend Client</b>", body_style), Paragraph("BackendApiClient", body_style), Paragraph("Background REST HTTP client communicating with external server endpoints.", body_style)]
    ]

    t_arch = Table(arch_data, colWidths=[100, 150, 254])
    t_arch.setStyle(TableStyle([
        ('BACKGROUND', (0,0), (-1,0), colors.HexColor("#1E1035")),
        ('TEXTCOLOR', (0,0), (-1,0), colors.white),
        ('GRID', (0,0), (-1,-1), 0.5, colors.HexColor("#CBD5E1")),
        ('ROWBACKGROUNDS', (0,1), (-1,-1), [colors.white, colors.HexColor("#F8FAFC")]),
        ('PADDING', (0,0), (-1,-1), 6),
        ('VALIGN', (0,0), (-1,-1), 'TOP')
    ]))
    story.append(t_arch)
    story.append(Spacer(1, 14))

    # Section 2: Automation Executors & 2-Step Like Logic
    story.append(Paragraph("2. Deep-Dive: Automation Executors & Touch Ingestion", h1_style))
    story.append(Paragraph(
        "A critical challenge in Hinge automation is executing likes. In Hinge, tapping a heart icon (1st click) "
        "opens a bottom sheet with an optional comment box. Sending a plain like requires clicking the 'Send Like' "
        "button (2nd click) without typing into the comment box or triggering soft-keyboard interference.", body_style
    ))

    story.append(Paragraph("A. RightSwipeExecutor (Like Workflow)", h2_style))
    story.append(Paragraph("• <b>Browse Phase:</b> Executes 1–4 random scrolls via ProfileScrollHelper with human-like reading pauses.", bullet_style))
    story.append(Paragraph("• <b>Candidate Selection:</b> Scans for visible heart nodes using LIKE_PHRASES ('like', 'heart') while excluding non-like controls. Uses center-weighted random selection (chooseCandidate).", bullet_style))
    story.append(Paragraph("• <b>Soft Keyboard Suppression (SUPPRESS_KEYBOARD = true):</b> Requests Accessibility SHOW_MODE_HIDDEN. This prevents the Android soft keyboard from popping up over the comment sheet when EditText gains focus.", bullet_style))
    story.append(Paragraph("• <b>2nd Click (Send Like Confirmation):</b> Waits 500ms–900ms for comment sheet animation, then locates 'Send Like' / 'Send a like' / 'Send priority like' nodes. Dispatches a hardware-level touch gesture (dispatchTapAt) directly to button coordinates.", bullet_style))
    story.append(Paragraph("• <b>Verification & Clean-up:</b> Confirms sheet closure after 700ms–1000ms. If the sheet remains open, performs GLOBAL_ACTION_BACK to cleanly close the sheet without skipping or stalling.", bullet_style))

    story.append(Paragraph("B. LeftSwipeExecutor (Pass Workflow)", h2_style))
    story.append(Paragraph("• Performs smooth profile scrolling, then scans the bottom-left region for Skip / X controls using SKIP_LABEL regex patterns, SKIP_GLYPHS, and SKIP_ID_TOKENS.", bullet_style))
    story.append(Paragraph("• Clicks the X button via accessibility or coordinate touch gesture, verifying profile transition.", bullet_style))

    story.append(Spacer(1, 14))

    # Section 3: Behavioral Strategy Modes
    story.append(Paragraph("3. Behavioral Swipe Strategy Preference Modes", h1_style))
    story.append(Paragraph(
        "HingeBot supports dynamic behavioral strategy preferences stored in SharedPreferences and configurable "
        "via the dashboard UI:", body_style
    ))

    strat_data = [
        [Paragraph("<b>Strategy Mode</b>", body_style), Paragraph("<b>Cycle Proportions (per 10 swipes)</b>", body_style), Paragraph("<b>Target Profile Behavior</b>", body_style)],
        [Paragraph("🔴 <b>Selective (More Rejects)</b>", body_style), Paragraph("1–4 Likes / 6–9 Passes (~70% Rejections)", body_style), Paragraph("Picky/Selective profile browsing. Default behavior mode.", body_style)],
        [Paragraph("🟢 <b>Generous (More Likes)</b>", body_style), Paragraph("6–9 Likes / 1–4 Passes (~70% Likes)", body_style), Paragraph("Enthusiastic/Generous liking mode for maximum reach.", body_style)],
        [Paragraph("🟡 <b>Balanced (50 / 50)</b>", body_style), Paragraph("5 Likes / 5 Passes (Equal Split)", body_style), Paragraph("Equal 50/50 randomized split.", body_style)]
    ]

    t_strat = Table(strat_data, colWidths=[130, 170, 204])
    t_strat.setStyle(TableStyle([
        ('BACKGROUND', (0,0), (-1,0), colors.HexColor("#7C3AED")),
        ('TEXTCOLOR', (0,0), (-1,0), colors.white),
        ('GRID', (0,0), (-1,-1), 0.5, colors.HexColor("#CBD5E1")),
        ('ROWBACKGROUNDS', (0,1), (-1,-1), [colors.white, colors.HexColor("#F8FAFC")]),
        ('PADDING', (0,0), (-1,-1), 6),
        ('VALIGN', (0,0), (-1,-1), 'MIDDLE')
    ]))
    story.append(t_strat)
    story.append(Spacer(1, 14))

    # Section 4: Backend REST API Integration
    story.append(Paragraph("4. Backend REST API Integration Specification", h1_style))
    story.append(Paragraph(
        "Backend synchronization is handled asynchronously on background threads by BackendApiClient, "
        "communicating with the Vercel REST API endpoint (<b>https://smartdiscovertbackend.vercel.app/api/v1</b>).", body_style
    ))

    api_data = [
        [Paragraph("<b>Endpoint</b>", body_style), Paragraph("<b>HTTP Method</b>", body_style), Paragraph("<b>Payload & Parameters</b>", body_style), Paragraph("<b>Purpose</b>", body_style)],
        [
            Paragraph("<b>/devices/register</b>", body_style),
            Paragraph("POST", body_style),
            Paragraph("<code>androidId, deviceModel, manufacturer, sdkVersion</code>", body_style),
            Paragraph("Registers phone hardware on initial launch & returns apiToken.", body_style)
        ],
        [
            Paragraph("<b>/sessions/start</b>", body_style),
            Paragraph("POST", body_style),
            Paragraph("<code>sessionId, deviceId, timestamp</code>", body_style),
            Paragraph("Notifies backend when automation starts.", body_style)
        ],
        [
            Paragraph("<b>/sessions/heartbeat</b>", body_style),
            Paragraph("POST", body_style),
            Paragraph("<code>sessionId, deviceId, state, rightCount, leftCount, totalCount, durationSec</code>", body_style),
            Paragraph("Periodic telemetry heartbeat keeping backend dashboard live.", body_style)
        ],
        [
            Paragraph("<b>/sessions/stop</b>", body_style),
            Paragraph("POST", body_style),
            Paragraph("<code>sessionId, deviceId, reason, durationSec</code><br/><i>reason: MANUAL_STOP, CAP_REACHED, DAILY_LIMIT, ERROR</i>", body_style),
            Paragraph("Reports session termination reason & final metrics.", body_style)
        ]
    ]

    t_api = Table(api_data, colWidths=[120, 50, 184, 150])
    t_api.setStyle(TableStyle([
        ('BACKGROUND', (0,0), (-1,0), colors.HexColor("#1E1035")),
        ('TEXTCOLOR', (0,0), (-1,0), colors.white),
        ('GRID', (0,0), (-1,-1), 0.5, colors.HexColor("#CBD5E1")),
        ('ROWBACKGROUNDS', (0,1), (-1,-1), [colors.white, colors.HexColor("#F8FAFC")]),
        ('PADDING', (0,0), (-1,-1), 6),
        ('VALIGN', (0,0), (-1,-1), 'TOP')
    ]))
    story.append(t_api)
    story.append(Spacer(1, 14))

    # Section 5: Session Reporting & System Share Sheet
    story.append(Paragraph("5. Session Reporting & System Share Sheet", h1_style))
    story.append(Paragraph(
        "Users can export session analytics at any time via the <b>Share Session Report</b> button on the dashboard. "
        "MainActivity generates a structured text summary and invokes Android's system chooser via <code>Intent.ACTION_SEND</code>.", body_style
    ))

    sample_report = (
        "🤖 HingeBot Session Report\n"
        "═════════════════════════\n"
        "📅 Date: 2026-11-22 20:15:30\n"
        "⏱ Session State: RUNNING\n"
        "⏳ Duration: 02:45\n"
        "ℹ️ Status: RIGHT ✓ (3 rights)\n\n"
        "📊 Swipe Statistics:\n"
        "• ❤️ Likes (Right): 3 / 8\n"
        "• ❌ Passes (Left): 5\n"
        "• 🔄 Total Swipes: 8 / 40\n\n"
        "Generated by HingeBot App"
    )
    story.append(Paragraph(sample_report.replace('\n', '<br/>'), code_style))
    story.append(Spacer(1, 14))

    # Section 6: Source Code File Directory
    story.append(Paragraph("6. Project File Reference Table", h1_style))

    file_data = [
        [Paragraph("<b>File Path</b>", body_style), Paragraph("<b>Key Responsibilities</b>", body_style)],
        [Paragraph("<b>RightSwipeExecutor.java</b>", body_style), Paragraph("Executes 2-step likes, heart selection, keyboard suppression, and Send Like gesture clicks.", body_style)],
        [Paragraph("<b>LeftSwipeExecutor.java</b>", body_style), Paragraph("Executes profile passes/rejections, X button locator, and screen transition verification.", body_style)],
        [Paragraph("<b>ProfileScrollHelper.java</b>", body_style), Paragraph("Dispatches curved smooth scroll gestures to browse profile content naturally.", body_style)],
        [Paragraph("<b>HingeAutomationService.java</b>", body_style), Paragraph("Core AccessibilityService delegating actions to executors and coordinating backend heartbeats.", body_style)],
        [Paragraph("<b>AutomationStateMachine.java</b>", body_style), Paragraph("Deterministic state machine generating dynamic strategy-based swipe cycles.", body_style)],
        [Paragraph("<b>BackendApiClient.java</b>", body_style), Paragraph("HTTP client managing device registration, session start/heartbeat/stop REST requests.", body_style)],
        [Paragraph("<b>MainActivity.java</b>", body_style), Paragraph("Dashboard UI, LiveData observation, strategy selection toggle, and session report sharing.", body_style)],
        [Paragraph("<b>FloatingOverlayService.java</b>", body_style), Paragraph("System overlay floating pill widget allowing quick start/pause/stop from any app.", body_style)],
        [Paragraph("<b>SessionRepository.java</b>", body_style), Paragraph("SharedPreferences storage for counts, session state, and strategy preferences.", body_style)]
    ]

    t_file = Table(file_data, colWidths=[160, 344])
    t_file.setStyle(TableStyle([
        ('BACKGROUND', (0,0), (-1,0), colors.HexColor("#7C3AED")),
        ('TEXTCOLOR', (0,0), (-1,0), colors.white),
        ('GRID', (0,0), (-1,-1), 0.5, colors.HexColor("#CBD5E1")),
        ('ROWBACKGROUNDS', (0,1), (-1,-1), [colors.white, colors.HexColor("#F8FAFC")]),
        ('PADDING', (0,0), (-1,-1), 6),
        ('VALIGN', (0,0), (-1,-1), 'TOP')
    ]))
    story.append(t_file)

    # Build document
    doc.build(story, canvasmaker=NumberedCanvas)
    print(f"PDF generated successfully at: {filename}")

if __name__ == '__main__':
    output_pdf = os.path.join(os.getcwd(), "HingeBot_Complete_Architecture_And_Backend_Integration.pdf")
    build_pdf(output_pdf)
