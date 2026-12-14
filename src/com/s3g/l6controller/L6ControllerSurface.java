package com.s3g.l6controller;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.SparseArray;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Fixed-performance Canvas UI scaled to the SM-T700 landscape display. */
final class L6ControllerSurface extends View {
    private static final float DESIGN_WIDTH = 1280f;
    private static final float DESIGN_HEIGHT = 800f;

    private static final int PAGE_MIX = 0;
    private static final int PAGE_SENDS_EQ = 1;
    private static final int PAGE_XFADE = 2;
    private static final int PAGE_MOTION = 3;
    private static final int PAGE_LFO_SETUP = 4;
    private static final int PAGE_SCENES = 5;
    private static final int PAGE_SETUP = 6;
    private static final String[] PAGE_NAMES = {
            "MIX", "SENDS / EQ", "XFADE", "MOTION", "LFO SETUP", "SCENES", "SETUP"
    };
    private static final String[] MOTION_BANK_NAMES = {
            "LEVEL", "PAN", "EQ HIGH", "EQ MID", "EQ LOW", "MID FREQ",
            "ST AUX", "EFX"
    };

    private static final int HIT_PARAMETER_H = 1;
    private static final int HIT_PARAMETER_V = 2;
    private static final int HIT_AUX_AMOUNT = 3;
    private static final int HIT_AUX_BALANCE = 4;
    private static final int HIT_CROSSFADE = 5;
    private static final int HIT_CROSS_TRIM_A = 6;
    private static final int HIT_CROSS_TRIM_B = 7;
    private static final int HIT_MORPH = 8;
    private static final int HIT_LFO_RATE = 9;
    private static final int HIT_LFO_DEPTH = 10;
    private static final int HIT_STEREO_AUX = 11;
    private static final int HIT_MOTION_FADER = 12;
    private static final int HIT_STEREO_AUX_MOTION = 13;
    private static final int HIT_BUTTON = 20;

    private static final int ACTION_PAGE = 100;
    private static final int ACTION_TOGGLE_PARAMETER = 200;
    private static final int ACTION_EQ_CHANNEL = 300;
    private static final int ACTION_AUX_LINK = 400;
    private static final int ACTION_EFX_TYPE = 401;
    private static final int ACTION_COMPRESSOR = 402;
    private static final int ACTION_CROSS_A = 410;
    private static final int ACTION_CROSS_B = 411;
    private static final int ACTION_CROSS_CURVE = 412;
    private static final int ACTION_TARGET_PREVIOUS = 420;
    private static final int ACTION_TARGET_NEXT = 421;
    private static final int ACTION_AUTOMATION_ARM = 422;
    private static final int ACTION_AUTOMATION_PLAY = 423;
    private static final int ACTION_AUTOMATION_CLEAR = 424;
    private static final int ACTION_LFO_PREVIOUS = 430;
    private static final int ACTION_LFO_NEXT = 431;
    private static final int ACTION_LFO_ENABLE = 432;
    private static final int ACTION_LFO_SHAPE = 433;
    private static final int ACTION_LFO_MODE = 434;
    private static final int ACTION_LFO_ASSIGN = 435;
    private static final int ACTION_LFO_RANGE = 436;
    private static final int ACTION_STORE_MODE = 440;
    private static final int ACTION_SCENE = 450;
    private static final int ACTION_HARDWARE_SCENE = 470;
    private static final int ACTION_CHANNEL_DOWN = 480;
    private static final int ACTION_CHANNEL_UP = 481;
    private static final int ACTION_PUSH = 482;
    private static final int ACTION_RESCAN = 483;
    private static final int ACTION_LEVEL_AUTOMATION_ARM = 500;
    private static final int ACTION_LEVEL_AUTOMATION_PLAY = 510;
    private static final int ACTION_LEVEL_AUTOMATION_CLEAR = 520;
    private static final int ACTION_SOLO = 530;
    private static final int ACTION_MOTION_BANK = 540;
    private static final int ACTION_MOTION_CHANNEL = 560;
    private static final int ACTION_MOTION_MODE = 570;
    private static final int ACTION_LFO_SLOT = 580;
    private static final int ACTION_MOTION_AUTOMATION_ARM = 600;
    private static final int ACTION_MOTION_AUTOMATION_PLAY = 610;
    private static final int ACTION_MOTION_AUTOMATION_CLEAR = 620;

    private static final int BACKGROUND = Color.rgb(10, 11, 13);
    private static final int PANEL = Color.rgb(25, 27, 30);
    private static final int HEADER = Color.rgb(18, 20, 23);
    private static final int TRACK = Color.rgb(45, 48, 53);
    private static final int BORDER = Color.rgb(83, 87, 93);
    private static final int LABEL = Color.rgb(168, 168, 168);
    private static final int VALUE = Color.rgb(146, 146, 146);
    private static final int TITLE = Color.rgb(200, 200, 200);
    private static final int ACCENT = Color.rgb(139, 176, 190);
    private static final int CONNECTED = Color.rgb(102, 205, 155);
    private static final int WARNING = Color.rgb(214, 166, 92);
    private static final int RECORD = Color.rgb(207, 92, 83);

    private static final class Hit {
        final RectF bounds;
        final int kind;
        final int argument;

        Hit(RectF bounds, int kind, int argument) {
            this.bounds = new RectF(bounds);
            this.kind = kind;
            this.argument = argument;
        }
    }

    private final L6ControllerActivity activity;
    private final L6Engine engine;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<Hit> hits = new ArrayList<>();
    private final SparseArray<Hit> activeHits = new SparseArray<>();
    private final Typeface typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL);

    private int page = PAGE_MIX;
    private boolean sceneStoreMode;
    private boolean pushArmed;

    L6ControllerSurface(L6ControllerActivity activity, L6Engine engine) {
        super(activity);
        this.activity = activity;
        this.engine = engine;
        paint.setTypeface(typeface);
        setBackgroundColor(BACKGROUND);
        setFocusable(true);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float sx = getWidth() / DESIGN_WIDTH;
        float sy = getHeight() / DESIGN_HEIGHT;
        canvas.save();
        canvas.scale(sx, sy);
        canvas.clipRect(0, 0, DESIGN_WIDTH, DESIGN_HEIGHT);
        canvas.drawColor(BACKGROUND);
        hits.clear();
        drawHeader(canvas);
        switch (page) {
            case PAGE_SENDS_EQ:
                drawSendsEq(canvas);
                break;
            case PAGE_XFADE:
                drawCrossfade(canvas);
                break;
            case PAGE_MOTION:
                drawMotion(canvas);
                break;
            case PAGE_LFO_SETUP:
                drawLfoSetup(canvas);
                break;
            case PAGE_SCENES:
                drawScenes(canvas);
                break;
            case PAGE_SETUP:
                drawSetup(canvas);
                break;
            case PAGE_MIX:
            default:
                drawMix(canvas);
                break;
        }
        drawFooter(canvas);
        canvas.restore();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        long now = System.nanoTime();

        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
            int index = event.getActionIndex();
            int pointer = event.getPointerId(index);
            float x = designX(event.getX(index));
            float y = designY(event.getY(index));
            Hit hit = hitAt(x, y);
            if (hit == null) return true;
            activeHits.put(pointer, hit);
            if (hit.kind == HIT_MOTION_FADER) selectMotionTarget(hit.argument);
            if (hit.kind == HIT_STEREO_AUX_MOTION) {
                selectMotionTarget(L6Parameters.channel(
                        L6Parameters.AUX_1, hit.argument * 2));
            }
            if (hit.kind == HIT_BUTTON) {
                performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            }
            if (hit.kind == HIT_STEREO_AUX_MOTION) {
                engine.beginStereoAuxTouch(hit.argument, now);
                updateHit(hit, x, y, now);
            } else if (hit.kind == HIT_PARAMETER_H || hit.kind == HIT_PARAMETER_V
                    || hit.kind == HIT_MOTION_FADER) {
                engine.beginTouch(hit.argument, now);
                updateHit(hit, x, y, now);
            } else if (hit.kind != HIT_BUTTON) {
                updateHit(hit, x, y, now);
            }
            invalidate();
            return true;
        }
        if (action == MotionEvent.ACTION_MOVE) {
            for (int index = 0; index < event.getPointerCount(); ++index) {
                Hit hit = activeHits.get(event.getPointerId(index));
                if (hit != null && hit.kind != HIT_BUTTON) {
                    updateHit(hit, designX(event.getX(index)), designY(event.getY(index)), now);
                }
            }
            invalidate();
            return true;
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_POINTER_UP) {
            int index = event.getActionIndex();
            int pointer = event.getPointerId(index);
            Hit hit = activeHits.get(pointer);
            if (hit != null) {
                float x = designX(event.getX(index));
                float y = designY(event.getY(index));
                if (hit.kind == HIT_STEREO_AUX_MOTION) {
                    engine.endStereoAuxTouch(hit.argument, now);
                } else if (hit.kind == HIT_PARAMETER_H || hit.kind == HIT_PARAMETER_V
                        || hit.kind == HIT_MOTION_FADER) {
                    engine.endTouch(hit.argument, now);
                } else if (hit.kind == HIT_BUTTON && hit.bounds.contains(x, y)) {
                    performAction(hit.argument, now);
                }
                activeHits.remove(pointer);
            }
            invalidate();
            return true;
        }
        if (action == MotionEvent.ACTION_CANCEL) {
            cancelActiveTouches(now);
            invalidate();
            return true;
        }
        return true;
    }

    private void drawHeader(Canvas canvas) {
        fill(canvas, new RectF(0, 0, DESIGN_WIDTH, 80), HEADER);
        text(canvas, "s3g  L6 CONTROLLER", 18, 50, 20, TITLE, Paint.Align.LEFT);
        float x = 280;
        float[] widths = {110, 165, 110, 125, 155, 130, 127};
        for (int index = 0; index < PAGE_NAMES.length; ++index) {
            RectF rect = new RectF(x, 12, x + widths[index], 68);
            button(canvas, rect, PAGE_NAMES[index], page == index, ACTION_PAGE + index);
            x += widths[index] + 10;
        }
    }

    private void drawFooter(Canvas canvas) {
        fill(canvas, new RectF(0, 758, DESIGN_WIDTH, 800), HEADER);
        int color = activity.midiConnected() ? CONNECTED : WARNING;
        text(canvas, activity.midiStatus(), 18, 784, 13, color, Paint.Align.LEFT);
        text(canvas, "FACTORY MAP  /  CH " + (activity.settings().midiChannel + 1)
                        + "  /  7-BIT CC", 1262, 784, 12, VALUE, Paint.Align.RIGHT);
    }

    private void drawMix(Canvas canvas) {
        float left = 18;
        float gap = 12;
        float width = (1244 - gap * 5) / 6f;
        for (int channel = 0; channel < 6; ++channel) {
            float x = left + channel * (width + gap);
            RectF outer = new RectF(x, 94, x + width, 744);
            int pair = channel / 2;
            panel(canvas, outer, "CH " + (channel + 1) + "  /  PAIR " + (pair + 1));
            int level = L6Parameters.channel(L6Parameters.LEVEL, channel);
            int automationState = engine.automationState(level);
            text(canvas, "LEVEL  " + automationShort(automationState), x + 12, 146, 11,
                    automationState == L6Engine.AUTOMATION_RECORDING ? RECORD : LABEL,
                    Paint.Align.LEFT);
            verticalSlider(canvas, new RectF(x + 32, 152, x + width - 32, 455),
                    level, engine.value(level), L6Parameters.formatValue(level, engine.value(level)));

            float automationButtonWidth = (width - 28) / 3f;
            button(canvas, new RectF(x + 10, 486, x + 10 + automationButtonWidth, 536),
                    automationState == L6Engine.AUTOMATION_RECORDING ? "REC" : "ARM",
                    automationState == L6Engine.AUTOMATION_ARMED
                            || automationState == L6Engine.AUTOMATION_RECORDING,
                    ACTION_LEVEL_AUTOMATION_ARM + channel);
            button(canvas, new RectF(x + 14 + automationButtonWidth, 486,
                            x + 14 + automationButtonWidth * 2, 536),
                    "PLAY", automationState == L6Engine.AUTOMATION_PLAYING,
                    ACTION_LEVEL_AUTOMATION_PLAY + channel);
            button(canvas, new RectF(x + 18 + automationButtonWidth * 2, 486,
                            x + width - 10, 536),
                    "CLR", false, ACTION_LEVEL_AUTOMATION_CLEAR + channel);

            int pan = L6Parameters.channel(L6Parameters.PAN, channel);
            text(canvas, "PAN", x + 10, 560, 11, LABEL, Paint.Align.LEFT);
            horizontalSlider(canvas, new RectF(x + 10, 566, x + width - 10, 614),
                    pan, engine.value(pan), L6Parameters.formatValue(pan, engine.value(pan)));
            int mute = L6Parameters.channel(L6Parameters.MUTE, channel);
            float center = x + width * .5f;
            coloredButton(canvas, new RectF(x + 10, 627, center - 4, 675), "MUTE",
                    engine.value(mute) >= 64, ACTION_TOGGLE_PARAMETER + mute,
                    Color.rgb(105, 42, 40), RECORD);
            coloredButton(canvas, new RectF(center + 4, 627, x + width - 10, 675), "SOLO",
                    engine.soloed(channel), ACTION_SOLO + channel,
                    Color.rgb(99, 79, 39), WARNING);
            if (channel == 2 || channel == 3) {
                int parameter = channel == 2 ? L6Parameters.MONO_CH_3 : L6Parameters.MONO_CH_4;
                button(canvas, new RectF(x + 10, 687, x + width - 10, 735), "MONO ×2",
                        engine.value(parameter) >= 64, ACTION_TOGGLE_PARAMETER + parameter);
            } else if (channel == 4 || channel == 5) {
                int parameter = channel == 4 ? L6Parameters.USB_CH_5 : L6Parameters.USB_CH_6;
                button(canvas, new RectF(x + 10, 687, x + width - 10, 735), "USB IN",
                        engine.value(parameter) >= 64, ACTION_TOGGLE_PARAMETER + parameter);
            } else {
                fill(canvas, new RectF(x + 10, 687, x + width - 10, 735), HEADER);
                stroke(canvas, new RectF(x + 10, 687, x + width - 10, 735), BORDER, 1);
                text(canvas, "STEREO PAIR " + (pair + 1), x + width * .5f, 716,
                        11, VALUE, Paint.Align.CENTER);
            }
        }
    }

    private void drawSendsEq(Canvas canvas) {
        button(canvas, new RectF(18, 94, 260, 148),
                "FX TYPE  " + L6Parameters.formatValue(L6Parameters.EFX_TYPE,
                        engine.value(L6Parameters.EFX_TYPE)),
                false, ACTION_EFX_TYPE);
        button(canvas, new RectF(276, 94, 518, 148), "COMPRESSOR",
                engine.value(L6Parameters.COMPRESSOR) >= 64, ACTION_COMPRESSOR);
        text(canvas, "STEREO SEND: ODD CHANNEL → AUX 1  /  EVEN CHANNEL → AUX 2",
                542, 126, 11, WARNING, Paint.Align.LEFT);

        float left = 18;
        float gap = 12;
        float width = (1244 - gap * 5) / 6f;
        for (int channel = 0; channel < 6; ++channel) {
            float x = left + channel * (width + gap);
            int pair = channel / 2;
            String side = channel % 2 == 0 ? "L → AUX 1" : "R → AUX 2";
            RectF outer = new RectF(x, 160, x + width, 744);
            panel(canvas, outer, "CH " + (channel + 1) + "  /  PAIR " + (pair + 1));

            int[] eqGroups = {L6Parameters.EQ_HIGH, L6Parameters.EQ_MID_FREQUENCY,
                    L6Parameters.EQ_MID, L6Parameters.EQ_LOW};
            String[] eqLabels = {"HI", "MID F", "MID", "LOW"};
            for (int row = 0; row < eqGroups.length; ++row) {
                int parameter = L6Parameters.channel(eqGroups[row], channel);
                float y = 201 + row * 50;
                text(canvas, eqLabels[row], x + 10, y + 27, 10, LABEL, Paint.Align.LEFT);
                horizontalSlider(canvas, new RectF(x + 49, y, x + width - 10, y + 42),
                        parameter, engine.value(parameter),
                        L6Parameters.formatValue(parameter, engine.value(parameter)));
            }

            text(canvas, "ST " + (pair * 2 + 1) + "/" + (pair * 2 + 2) + "  " + side,
                    x + 10, 421, 9, WARNING, Paint.Align.LEFT);
            macroHorizontal(canvas, new RectF(x + 10, 429, x + width - 10, 483),
                    engine.stereoAuxMotionValue(pair), HIT_STEREO_AUX, pair);

            int efx = L6Parameters.channel(L6Parameters.EFX_SEND, channel);
            text(canvas, "EFX SEND", x + 10, 513, 10, LABEL, Paint.Align.LEFT);
            horizontalSlider(canvas, new RectF(x + 10, 521, x + width - 10, 575),
                    efx, engine.value(efx), L6Parameters.formatValue(efx, engine.value(efx)));

            text(canvas, "LINKED SEND CONTROL", x + width * .5f, 626,
                    10, VALUE, Paint.Align.CENTER);
            text(canvas, side, x + width * .5f, 652,
                    11, WARNING, Paint.Align.CENTER);
        }
    }

    private void drawSends(Canvas canvas) {
        button(canvas, new RectF(18, 72, 194, 106), "AUX 1/2 LINK",
                engine.auxLinked(), ACTION_AUX_LINK);
        text(canvas, engine.auxLinked()
                        ? "PAIRED CONTROL OF TWO MONO BUSES  /  BALANCE ATTENUATES ONE SIDE"
                        : "INDEPENDENT AUX 1 AND AUX 2 SENDS",
                210, 94, 11, engine.auxLinked() ? WARNING : VALUE, Paint.Align.LEFT);
        button(canvas, new RectF(864, 72, 1054, 106),
                "EFX  " + L6Parameters.formatValue(L6Parameters.EFX_TYPE,
                        engine.value(L6Parameters.EFX_TYPE)),
                false, ACTION_EFX_TYPE);
        button(canvas, new RectF(1070, 72, 1262, 106), "COMPRESSOR",
                engine.value(L6Parameters.COMPRESSOR) >= 64, ACTION_COMPRESSOR);

        float left = 18;
        float gap = 12;
        float width = (1244 - gap * 5) / 6f;
        for (int channel = 0; channel < 6; ++channel) {
            float x = left + channel * (width + gap);
            RectF outer = new RectF(x, 118, x + width, 744);
            panel(canvas, outer, "CHANNEL " + (channel + 1));
            if (engine.auxLinked()) {
                text(canvas, "AUX AMOUNT", x + width * .5f, 154, 11, LABEL, Paint.Align.CENTER);
                macroVertical(canvas, new RectF(x + 60, 172, x + width - 60, 505),
                        engine.auxAmount(channel), HIT_AUX_AMOUNT, channel);
                text(canvas, "BAL  " + balanceText(engine.auxBalance(channel)),
                        x + 15, 543, 11, LABEL, Paint.Align.LEFT);
                macroHorizontal(canvas, new RectF(x + 15, 552, x + width - 15, 586),
                        engine.auxBalance(channel), HIT_AUX_BALANCE, channel);
            } else {
                int aux1 = L6Parameters.channel(L6Parameters.AUX_1, channel);
                int aux2 = L6Parameters.channel(L6Parameters.AUX_2, channel);
                text(canvas, "AUX1", x + width * .30f, 154, 11, LABEL, Paint.Align.CENTER);
                text(canvas, "AUX2", x + width * .70f, 154, 11, LABEL, Paint.Align.CENTER);
                verticalSlider(canvas, new RectF(x + 28, 172, x + width * .49f, 586),
                        aux1, engine.value(aux1), L6Parameters.formatValue(aux1, engine.value(aux1)));
                verticalSlider(canvas, new RectF(x + width * .51f, 172, x + width - 28, 586),
                        aux2, engine.value(aux2), L6Parameters.formatValue(aux2, engine.value(aux2)));
            }
            int efx = L6Parameters.channel(L6Parameters.EFX_SEND, channel);
            text(canvas, "EFX", x + 15, 630, 11, LABEL, Paint.Align.LEFT);
            horizontalSlider(canvas, new RectF(x + 15, 640, x + width - 15, 682),
                    efx, engine.value(efx), L6Parameters.formatValue(efx, engine.value(efx)));
        }
    }

    private void drawEq(Canvas canvas) {
        text(canvas, "CHANNEL", 18, 92, 12, LABEL, Paint.Align.LEFT);
        for (int channel = 0; channel < 6; ++channel) {
            button(canvas, new RectF(108 + channel * 92, 72, 190 + channel * 92, 106),
                    Integer.toString(channel + 1), activity.settings().selectedEqChannel == channel,
                    ACTION_EQ_CHANNEL + channel);
        }
        int channel = activity.settings().selectedEqChannel;
        RectF outer = new RectF(18, 122, 1262, 744);
        panel(canvas, outer, "CHANNEL " + (channel + 1) + " EQUALIZER");
        int[] groups = {L6Parameters.EQ_HIGH, L6Parameters.EQ_MID_FREQUENCY,
                L6Parameters.EQ_MID, L6Parameters.EQ_LOW};
        String[] labels = {"HIGH  10 kHz SHELF", "MID FREQUENCY  100 Hz–8 kHz",
                "MID LEVEL", "LOW  100 Hz SHELF"};
        for (int row = 0; row < groups.length; ++row) {
            int parameter = L6Parameters.channel(groups[row], channel);
            float y = 184 + row * 130;
            text(canvas, labels[row], 54, y, 14, LABEL, Paint.Align.LEFT);
            horizontalSlider(canvas, new RectF(54, y + 20, 1226, y + 74),
                    parameter, engine.value(parameter),
                    L6Parameters.formatValue(parameter, engine.value(parameter)));
        }
    }

    private void drawCrossfade(Canvas canvas) {
        RectF outer = new RectF(18, 94, 1262, 744);
        panel(canvas, outer, "CHANNEL CROSSFADER");
        button(canvas, new RectF(54, 124, 268, 168), "A  /  CH " + (engine.crossfadeA() + 1),
                true, ACTION_CROSS_A);
        button(canvas, new RectF(1012, 124, 1226, 168), "B  /  CH " + (engine.crossfadeB() + 1),
                true, ACTION_CROSS_B);
        button(canvas, new RectF(515, 124, 765, 168),
                engine.crossfadeCurve() == L6Engine.CROSSFADE_LINEAR ? "LINEAR" : "EQUAL POWER*",
                false, ACTION_CROSS_CURVE);

        text(canvas, "A TRIM", 54, 230, 12, LABEL, Paint.Align.LEFT);
        macroHorizontal(canvas, new RectF(54, 244, 560, 292), engine.crossfadeTrimA(),
                HIT_CROSS_TRIM_A, 0);
        text(canvas, "B TRIM", 720, 230, 12, LABEL, Paint.Align.LEFT);
        macroHorizontal(canvas, new RectF(720, 244, 1226, 292), engine.crossfadeTrimB(),
                HIT_CROSS_TRIM_B, 0);

        text(canvas, "CROSSFADE", 640, 370, 14, LABEL, Paint.Align.CENTER);
        macroHorizontal(canvas, new RectF(86, 400, 1194, 510), engine.crossfadeValue(),
                HIT_CROSSFADE, 0);
        text(canvas, "A", 86, 544, 16, TITLE, Paint.Align.LEFT);
        text(canvas, "B", 1194, 544, 16, TITLE, Paint.Align.RIGHT);
        int levelA = engine.value(L6Parameters.channel(L6Parameters.LEVEL, engine.crossfadeA()));
        int levelB = engine.value(L6Parameters.channel(L6Parameters.LEVEL, engine.crossfadeB()));
        text(canvas, "CH " + (engine.crossfadeA() + 1) + "  " + levelA,
                86, 600, 18, ACCENT, Paint.Align.LEFT);
        text(canvas, "CH " + (engine.crossfadeB() + 1) + "  " + levelB,
                1194, 600, 18, ACCENT, Paint.Align.RIGHT);
        text(canvas, "* EQUAL POWER IS AN APPROXIMATION IN THE L6'S 7-BIT LEVEL DOMAIN",
                640, 690, 11, WARNING, Paint.Align.CENTER);
    }

    private void drawMotion(Canvas canvas) {
        int target = activity.settings().motionTarget;
        int bank = L6Parameters.motionBankForParameter(target);
        if (bank < 0) bank = 0;

        RectF bankPanel = new RectF(18, 94, 1262, 174);
        panel(canvas, bankPanel, "MOTION TARGET BANK");
        float bankLeft = 36;
        float bankGap = 8;
        float bankWidth = (1208 - bankGap * (MOTION_BANK_NAMES.length - 1))
                / MOTION_BANK_NAMES.length;
        for (int index = 0; index < MOTION_BANK_NAMES.length; ++index) {
            float x = bankLeft + index * (bankWidth + bankGap);
            button(canvas, new RectF(x, 128, x + bankWidth, 164),
                    MOTION_BANK_NAMES[index], bank == index, ACTION_MOTION_BANK + index);
        }

        float itemLeft = 18;
        float itemGap = 12;
        int itemCount = L6Parameters.motionBankItemCount(bank);
        boolean stereoAuxBank = L6Parameters.MOTION_BANK_GROUPS[bank]
                == L6Parameters.MOTION_STEREO_AUX_GROUP;
        float itemWidth = (1244 - itemGap * (itemCount - 1)) / itemCount;
        int selectedItem = L6Parameters.motionBankItemForParameter(target);
        for (int item = 0; item < itemCount; ++item) {
            float x = itemLeft + item * (itemWidth + itemGap);
            int parameter = L6Parameters.motionBankParameter(bank, item);
            int automationState = engine.automationState(parameter);
            RectF outer = new RectF(x, 184, x + itemWidth, 744);
            String itemName = stereoAuxBank
                    ? "PAIR " + (item * 2 + 1) + "/" + (item * 2 + 2)
                    : "CH " + (item + 1);
            panel(canvas, outer, itemName + "  /  " + automationShort(automationState));
            if (item == selectedItem) stroke(canvas, outer, ACCENT, 3);
            RectF fader = new RectF(x + (stereoAuxBank ? 90 : 35), 222,
                    x + itemWidth - (stereoAuxBank ? 90 : 35), 500);
            if (stereoAuxBank) {
                int value = engine.stereoAuxMotionValue(item);
                stereoAuxMotionSlider(canvas, fader, item, value,
                        Math.round(value * 100f / 127f) + "%");
            } else {
                motionVerticalSlider(canvas, fader, parameter, engine.value(parameter),
                        L6Parameters.formatValue(parameter, engine.value(parameter)));
            }
            boolean lfoItem = engine.motionMode(parameter) == L6Engine.MOTION_LFO;
            coloredButton(canvas, new RectF(x + 10, 512, x + itemWidth - 10, 554),
                    lfoItem ? "LFO" : "TOUCH", true, ACTION_MOTION_MODE + item,
                    lfoItem ? Color.rgb(99, 79, 39) : Color.rgb(61, 75, 82),
                    lfoItem ? WARNING : ACCENT);

            float automationButtonWidth = (itemWidth - 28) / 3f;
            button(canvas, new RectF(x + 10, 566, x + 10 + automationButtonWidth, 612),
                    automationState == L6Engine.AUTOMATION_RECORDING ? "REC" : "ARM",
                    automationState == L6Engine.AUTOMATION_ARMED
                            || automationState == L6Engine.AUTOMATION_RECORDING,
                    ACTION_MOTION_AUTOMATION_ARM + item);
            button(canvas, new RectF(x + 14 + automationButtonWidth, 566,
                            x + 14 + automationButtonWidth * 2, 612),
                    "PLAY", automationState == L6Engine.AUTOMATION_PLAYING,
                    ACTION_MOTION_AUTOMATION_PLAY + item);
            button(canvas, new RectF(x + 18 + automationButtonWidth * 2, 566,
                            x + itemWidth - 10, 612),
                    "CLR", false, ACTION_MOTION_AUTOMATION_CLEAR + item);
            text(canvas, automationDescription(automationState), x + itemWidth * .5f, 650, 9,
                automationState == L6Engine.AUTOMATION_RECORDING ? RECORD : VALUE,
                    Paint.Align.CENTER);
            text(canvas, lfoItem ? "LFO ROUTED" : "ARM, THEN MOVE",
                    x + itemWidth * .5f, 688, 9, lfoItem ? WARNING : ACCENT,
                    Paint.Align.CENTER);
        }
    }

    private void drawLfoSetup(Canvas canvas) {
        int target = activity.settings().motionTarget;
        int slot = activity.settings().selectedLfo;
        L6Engine.Lfo lfo = engine.lfo(slot);
        RectF outer = new RectF(18, 94, 1262, 744);
        panel(canvas, outer, "LFO SETUP");

        float slotLeft = 48;
        float slotGap = 10;
        float slotWidth = (1184 - slotGap * 7) / 8f;
        for (int index = 0; index < L6Engine.LFO_SLOTS; ++index) {
            float x = slotLeft + index * (slotWidth + slotGap);
            button(canvas, new RectF(x, 132, x + slotWidth, 180),
                    Integer.toString(index + 1), slot == index, ACTION_LFO_SLOT + index);
        }
        text(canvas, "SLOT " + (slot + 1) + "  /  TARGET  "
                        + L6Parameters.SHORT_NAME[lfo.target],
                48, 225, 14, TITLE, Paint.Align.LEFT);
        text(canvas, "MOTION SELECTION  " + L6Parameters.SHORT_NAME[target],
                48, 254, 11, LABEL, Paint.Align.LEFT);
        button(canvas, new RectF(866, 202, 1232, 250), "ASSIGN MOTION SELECTION",
                lfo.target == target, ACTION_LFO_ASSIGN);

        button(canvas, new RectF(48, 284, 312, 338), "LFO ON", lfo.enabled,
                ACTION_LFO_ENABLE);
        button(canvas, new RectF(326, 284, 590, 338), lfoShape(lfo.shape), false,
                ACTION_LFO_SHAPE);
        button(canvas, new RectF(604, 284, 868, 338), lfoMode(lfo.mode), false,
                ACTION_LFO_MODE);
        button(canvas, new RectF(882, 284, 1232, 338), lfoRange(lfo.range),
                lfo.range == L6Engine.LFO_RANGE_FULL, ACTION_LFO_RANGE);

        text(canvas, String.format(Locale.US, "RATE  %.2f Hz", lfo.rateHz),
                48, 385, 12, LABEL, Paint.Align.LEFT);
        float ratePosition = (float) (Math.log(lfo.rateHz / .02) / Math.log(500.0));
        macroHorizontalNormalized(canvas, new RectF(48, 400, 1232, 478), ratePosition,
                HIT_LFO_RATE, slot);
        text(canvas, "DEPTH  " + Math.round(lfo.depth * 100f / 127f) + "%",
                48, 535, 12,
                lfo.range == L6Engine.LFO_RANGE_FULL ? VALUE : LABEL, Paint.Align.LEFT);
        macroHorizontal(canvas, new RectF(48, 550, 1232, 628), lfo.depth,
                HIT_LFO_DEPTH, slot);
        text(canvas, lfo.range == L6Engine.LFO_RANGE_FULL
                        ? "FULL RANGE MAPS THE WAVEFORM DIRECTLY TO 0–127; DEPTH IS BYPASSED."
                        : "OFFSET APPLIES DEPTH AROUND / ABOVE / BELOW THE CURRENT VALUE.",
                48, 682, 11,
                lfo.range == L6Engine.LFO_RANGE_FULL ? WARNING : ACCENT,
                Paint.Align.LEFT);
        text(canvas, "EFFECTIVE VALUE  " + L6Parameters.formatValue(lfo.target,
                        engine.value(lfo.target)),
                1232, 682, 11, VALUE, Paint.Align.RIGHT);
    }

    private void drawScenes(Canvas canvas) {
        RectF outer = new RectF(18, 94, 1262, 744);
        panel(canvas, outer, "TABLET SCENES AND INTERPOLATION");
        button(canvas, new RectF(48, 122, 224, 164), "STORE MODE", sceneStoreMode,
                ACTION_STORE_MODE);
        text(canvas, sceneStoreMode ? "SELECT A SLOT TO OVERWRITE" : "SELECT A SLOT TO RECALL",
                246, 149, 12, sceneStoreMode ? WARNING : VALUE, Paint.Align.LEFT);

        for (int slot = 0; slot < 8; ++slot) {
            int column = slot % 4;
            int row = slot / 4;
            float x = 48 + column * 294;
            float y = 202 + row * 104;
            String name = engine.scenePresent(slot) ? engine.sceneName(slot) : "EMPTY " + (slot + 1);
            button(canvas, new RectF(x, y, x + 264, y + 72), name,
                    engine.scenePresent(slot), ACTION_SCENE + slot);
        }

        text(canvas, "MORPH TIME  " + morphText(activity.settings().morphMs),
                48, 460, 12, LABEL, Paint.Align.LEFT);
        float morph = Math.min(1f, activity.settings().morphMs / 10_000f);
        macroHorizontalNormalized(canvas, new RectF(48, 478, 1232, 530), morph,
                HIT_MORPH, 0);

        text(canvas, "L6 HARDWARE SCENES", 48, 606, 12, LABEL, Paint.Align.LEFT);
        for (int scene = 0; scene < 3; ++scene) {
            button(canvas, new RectF(276 + scene * 200, 574, 454 + scene * 200, 622),
                    "SCENE " + (char) ('A' + scene), activity.hardwareScene() == scene,
                    ACTION_HARDWARE_SCENE + scene);
        }
        text(canvas, "TABLET SCENES SEND THE KNOWN CC STATE. HARDWARE SCENES SEND PROGRAM CHANGE 0–2.",
                48, 686, 11, VALUE, Paint.Align.LEFT);
    }

    private void drawSetup(Canvas canvas) {
        RectF left = new RectF(18, 94, 626, 744);
        RectF right = new RectF(642, 94, 1262, 744);
        panel(canvas, left, "MIDI CONNECTION");
        panel(canvas, right, "STATE SAFETY");

        text(canvas, activity.midiStatus(), 48, 146, 15,
                activity.midiConnected() ? CONNECTED : WARNING, Paint.Align.LEFT);
        text(canvas, "USB PORT 2  /  BLE MIDI IN + OUT", 48, 184, 11, VALUE, Paint.Align.LEFT);
        button(canvas, new RectF(48, 220, 300, 264), "RESCAN USB / BLE", false, ACTION_RESCAN);
        text(canvas, "BLE REQUIRES ANDROID NEARBY-DEVICES ACCESS.",
                48, 300, 10, VALUE, Paint.Align.LEFT);

        text(canvas, "MIDI CHANNEL", 48, 338, 12, LABEL, Paint.Align.LEFT);
        button(canvas, new RectF(48, 362, 110, 406), "−", false, ACTION_CHANNEL_DOWN);
        text(canvas, Integer.toString(activity.settings().midiChannel + 1),
                174, 397, 26, TITLE, Paint.Align.CENTER);
        button(canvas, new RectF(238, 362, 300, 406), "+", false, ACTION_CHANNEL_UP);
        text(canvas, "MATCH THIS TO THE L6 EDITOR MIDI CHANNEL.",
                48, 448, 11, VALUE, Paint.Align.LEFT);

        text(canvas, "FACTORY CC MAP", 48, 532, 12, LABEL, Paint.Align.LEFT);
        text(canvas, "EQ 1–38  /  AUX 43–58  /  EFX 63–68", 48, 568, 11, VALUE, Paint.Align.LEFT);
        text(canvas, "PAN 73–78  /  LEVEL 83–88  /  MUTE 93–104", 48, 596, 11, VALUE, Paint.Align.LEFT);
        text(canvas, "MONO 109–110  /  USB 113–114  /  GLOBAL 117 + 119",
                48, 624, 11, VALUE, Paint.Align.LEFT);

        text(canvas, "CONNECTING NEVER PUSHES STORED VALUES.",
                672, 146, 13, CONNECTED, Paint.Align.LEFT);
        text(canvas, "USE THIS ONLY WHEN THE TABLET SHOULD BECOME", 672, 192, 11, VALUE,
                Paint.Align.LEFT);
        text(canvas, "THE AUTHORITATIVE MIX STATE.", 672, 220, 11, VALUE, Paint.Align.LEFT);
        button(canvas, new RectF(672, 270, 1036, 324),
                pushArmed ? "CONFIRM PUSH STATE" : "PUSH TABLET STATE",
                pushArmed, ACTION_PUSH);
        if (pushArmed) {
            text(canvas, "TAP AGAIN TO SEND ALL 66 PARAMETERS.",
                    672, 360, 12, WARNING, Paint.Align.LEFT);
        }

        text(canvas, "LIMITS", 672, 470, 12, LABEL, Paint.Align.LEFT);
        text(canvas, "• CONTROL RESOLUTION IS 0–127.", 672, 506, 11, VALUE, Paint.Align.LEFT);
        text(canvas, "• AUX LINK DOES NOT CHANGE L6 AUDIO TOPOLOGY.",
                672, 536, 11, VALUE, Paint.Align.LEFT);
        text(canvas, "• CUSTOM L6 CC MAPS ARE NOT READ IN THIS BUILD.",
                672, 566, 11, VALUE, Paint.Align.LEFT);
        text(canvas, "• MASTER, MONITOR AND EFX RETURN ARE NOT MIDI PARAMETERS.",
                672, 596, 11, VALUE, Paint.Align.LEFT);
    }

    private void updateHit(Hit hit, float x, float y, long now) {
        if (hit == null) return;
        int value;
        switch (hit.kind) {
            case HIT_PARAMETER_H:
                value = horizontalValue(hit.bounds, x);
                engine.touch(hit.argument, value, now);
                break;
            case HIT_PARAMETER_V:
                value = verticalValue(hit.bounds, y);
                engine.touch(hit.argument, value, now);
                break;
            case HIT_MOTION_FADER:
                value = verticalValue(hit.bounds, y);
                engine.touch(hit.argument, value, now);
                break;
            case HIT_STEREO_AUX_MOTION:
                engine.touchStereoAux(hit.argument, verticalValue(hit.bounds, y), now);
                break;
            case HIT_AUX_AMOUNT:
                engine.setAuxAmount(hit.argument, verticalValue(hit.bounds, y), now);
                break;
            case HIT_AUX_BALANCE:
                engine.setAuxBalance(hit.argument, horizontalValue(hit.bounds, x), now);
                break;
            case HIT_STEREO_AUX:
                engine.setStereoAuxAmount(hit.argument,
                        horizontalValue(hit.bounds, x), now);
                break;
            case HIT_CROSSFADE:
                engine.setCrossfade(horizontalValue(hit.bounds, x), now);
                break;
            case HIT_CROSS_TRIM_A:
                engine.setCrossfadeTrims(horizontalValue(hit.bounds, x),
                        engine.crossfadeTrimB(), now);
                break;
            case HIT_CROSS_TRIM_B:
                engine.setCrossfadeTrims(engine.crossfadeTrimA(),
                        horizontalValue(hit.bounds, x), now);
                break;
            case HIT_MORPH:
                activity.setMorphMs(Math.round(normalizedX(hit.bounds, x) * 10_000));
                break;
            case HIT_LFO_RATE:
                double rate = .02 * Math.pow(500.0, normalizedX(hit.bounds, x));
                engine.setLfoRate(hit.argument, rate);
                break;
            case HIT_LFO_DEPTH:
                engine.setLfoDepth(hit.argument, horizontalValue(hit.bounds, x));
                break;
            default:
                break;
        }
    }

    private void performAction(int action, long now) {
        if (action >= ACTION_PAGE && action < ACTION_PAGE + PAGE_NAMES.length) {
            cancelActiveTouches(now);
            page = action - ACTION_PAGE;
            pushArmed = false;
            return;
        }
        if (action >= ACTION_TOGGLE_PARAMETER
                && action < ACTION_TOGGLE_PARAMETER + L6Parameters.COUNT) {
            engine.toggle(action - ACTION_TOGGLE_PARAMETER, now);
            return;
        }
        if (action >= ACTION_EQ_CHANNEL && action < ACTION_EQ_CHANNEL + 6) {
            activity.settings().selectedEqChannel = action - ACTION_EQ_CHANNEL;
            return;
        }
        if (action >= ACTION_LEVEL_AUTOMATION_ARM
                && action < ACTION_LEVEL_AUTOMATION_ARM + 6) {
            int channel = action - ACTION_LEVEL_AUTOMATION_ARM;
            int parameter = L6Parameters.channel(L6Parameters.LEVEL, channel);
            activity.settings().motionTarget = parameter;
            engine.armAutomation(parameter);
            return;
        }
        if (action >= ACTION_LEVEL_AUTOMATION_PLAY
                && action < ACTION_LEVEL_AUTOMATION_PLAY + 6) {
            int channel = action - ACTION_LEVEL_AUTOMATION_PLAY;
            int parameter = L6Parameters.channel(L6Parameters.LEVEL, channel);
            activity.settings().motionTarget = parameter;
            engine.toggleAutomationPlayback(parameter, now);
            return;
        }
        if (action >= ACTION_LEVEL_AUTOMATION_CLEAR
                && action < ACTION_LEVEL_AUTOMATION_CLEAR + 6) {
            int channel = action - ACTION_LEVEL_AUTOMATION_CLEAR;
            int parameter = L6Parameters.channel(L6Parameters.LEVEL, channel);
            activity.settings().motionTarget = parameter;
            engine.clearAutomation(parameter);
            return;
        }
        if (action >= ACTION_SOLO && action < ACTION_SOLO + 6) {
            engine.toggleSolo(action - ACTION_SOLO, now);
            return;
        }
        if (action >= ACTION_MOTION_BANK
                && action < ACTION_MOTION_BANK + MOTION_BANK_NAMES.length) {
            int bank = action - ACTION_MOTION_BANK;
            int channel = L6Parameters.channelOf(activity.settings().motionTarget);
            int item = L6Parameters.MOTION_BANK_GROUPS[bank]
                    == L6Parameters.MOTION_STEREO_AUX_GROUP ? channel / 2 : channel;
            selectMotionTarget(L6Parameters.motionBankParameter(bank, item));
            return;
        }
        if (action >= ACTION_MOTION_CHANNEL && action < ACTION_MOTION_CHANNEL + 6) {
            int bank = L6Parameters.motionBankForParameter(activity.settings().motionTarget);
            if (bank < 0) bank = 0;
            int parameter = L6Parameters.motionBankParameter(
                    bank, action - ACTION_MOTION_CHANNEL);
            activity.settings().motionTarget = parameter;
            if (engine.motionMode(parameter) == L6Engine.MOTION_LFO) {
                for (int index = 0; index < L6Engine.LFO_SLOTS; ++index) {
                    if (engine.lfo(index).target == parameter) {
                        activity.settings().selectedLfo = index;
                        break;
                    }
                }
            }
            return;
        }
        if (action >= ACTION_MOTION_MODE && action < ACTION_MOTION_MODE + 6) {
            int bank = L6Parameters.motionBankForParameter(activity.settings().motionTarget);
            if (bank < 0) bank = 0;
            int parameter = L6Parameters.motionBankParameter(bank, action - ACTION_MOTION_MODE);
            selectMotionTarget(parameter);
            int mode = engine.motionMode(parameter) == L6Engine.MOTION_TOUCH
                    ? L6Engine.MOTION_LFO : L6Engine.MOTION_TOUCH;
            engine.setMotionMode(parameter, mode, activity.settings().selectedLfo, now);
            return;
        }
        if (action >= ACTION_LFO_SLOT && action < ACTION_LFO_SLOT + L6Engine.LFO_SLOTS) {
            activity.settings().selectedLfo = action - ACTION_LFO_SLOT;
            return;
        }
        if (action >= ACTION_MOTION_AUTOMATION_ARM
                && action < ACTION_MOTION_AUTOMATION_ARM + 6) {
            int bank = L6Parameters.motionBankForParameter(activity.settings().motionTarget);
            if (bank < 0) bank = 0;
            int parameter = L6Parameters.motionBankParameter(
                    bank, action - ACTION_MOTION_AUTOMATION_ARM);
            selectMotionTarget(parameter);
            engine.armAutomation(parameter);
            return;
        }
        if (action >= ACTION_MOTION_AUTOMATION_PLAY
                && action < ACTION_MOTION_AUTOMATION_PLAY + 6) {
            int bank = L6Parameters.motionBankForParameter(activity.settings().motionTarget);
            if (bank < 0) bank = 0;
            int parameter = L6Parameters.motionBankParameter(
                    bank, action - ACTION_MOTION_AUTOMATION_PLAY);
            selectMotionTarget(parameter);
            engine.toggleAutomationPlayback(parameter, now);
            return;
        }
        if (action >= ACTION_MOTION_AUTOMATION_CLEAR
                && action < ACTION_MOTION_AUTOMATION_CLEAR + 6) {
            int bank = L6Parameters.motionBankForParameter(activity.settings().motionTarget);
            if (bank < 0) bank = 0;
            int parameter = L6Parameters.motionBankParameter(
                    bank, action - ACTION_MOTION_AUTOMATION_CLEAR);
            selectMotionTarget(parameter);
            engine.clearAutomation(parameter);
            return;
        }
        if (action == ACTION_AUX_LINK) {
            engine.setAuxLinked(!engine.auxLinked());
            return;
        }
        if (action == ACTION_EFX_TYPE) {
            int current = engine.baseValue(L6Parameters.EFX_TYPE);
            int next = current <= 25 ? 26 : current <= 50 ? 51
                    : current <= 76 ? 80 : current <= 101 ? 105 : 1;
            engine.beginTouch(L6Parameters.EFX_TYPE, now);
            engine.touch(L6Parameters.EFX_TYPE, next, now);
            engine.endTouch(L6Parameters.EFX_TYPE, now);
            return;
        }
        if (action == ACTION_COMPRESSOR) {
            engine.toggle(L6Parameters.COMPRESSOR, now);
            return;
        }
        if (action == ACTION_CROSS_A) {
            int next = nextStereoChannel(engine.crossfadeA());
            if (next == engine.crossfadeB()) next = nextStereoChannel(next);
            engine.setCrossfadePair(next, engine.crossfadeB());
            return;
        }
        if (action == ACTION_CROSS_B) {
            int next = nextStereoChannel(engine.crossfadeB());
            if (next == engine.crossfadeA()) next = nextStereoChannel(next);
            engine.setCrossfadePair(engine.crossfadeA(), next);
            return;
        }
        if (action == ACTION_CROSS_CURVE) {
            engine.setCrossfadeCurve(engine.crossfadeCurve() == L6Engine.CROSSFADE_LINEAR
                    ? L6Engine.CROSSFADE_EQUAL_POWER : L6Engine.CROSSFADE_LINEAR);
            engine.setCrossfade(engine.crossfadeValue(), now);
            return;
        }
        if (action == ACTION_TARGET_PREVIOUS || action == ACTION_TARGET_NEXT) {
            activity.settings().motionTarget = nextContinuous(activity.settings().motionTarget,
                    action == ACTION_TARGET_NEXT ? 1 : -1);
            return;
        }
        if (action == ACTION_AUTOMATION_ARM) {
            engine.armAutomation(activity.settings().motionTarget);
            return;
        }
        if (action == ACTION_AUTOMATION_PLAY) {
            engine.toggleAutomationPlayback(activity.settings().motionTarget, now);
            return;
        }
        if (action == ACTION_AUTOMATION_CLEAR) {
            engine.clearAutomation(activity.settings().motionTarget);
            return;
        }
        if (action == ACTION_LFO_PREVIOUS || action == ACTION_LFO_NEXT) {
            int direction = action == ACTION_LFO_NEXT ? 1 : -1;
            activity.settings().selectedLfo = Math.floorMod(
                    activity.settings().selectedLfo + direction, L6Engine.LFO_SLOTS);
            return;
        }
        int slot = activity.settings().selectedLfo;
        L6Engine.Lfo lfo = engine.lfo(slot);
        if (action == ACTION_LFO_ENABLE) {
            engine.setLfoEnabled(slot, !lfo.enabled, now);
        } else if (action == ACTION_LFO_SHAPE) {
            engine.setLfoShape(slot, lfo.shape + 1);
        } else if (action == ACTION_LFO_MODE) {
            engine.setLfoMode(slot, lfo.mode + 1);
        } else if (action == ACTION_LFO_RANGE) {
            engine.setLfoRange(slot, lfo.range == L6Engine.LFO_RANGE_FULL
                    ? L6Engine.LFO_RANGE_OFFSET : L6Engine.LFO_RANGE_FULL);
        } else if (action == ACTION_LFO_ASSIGN) {
            engine.setMotionMode(activity.settings().motionTarget,
                    L6Engine.MOTION_LFO, slot, now);
        } else if (action == ACTION_STORE_MODE) {
            sceneStoreMode = !sceneStoreMode;
        } else if (action >= ACTION_SCENE && action < ACTION_SCENE + 8) {
            int scene = action - ACTION_SCENE;
            if (sceneStoreMode) {
                engine.captureScene(scene);
                sceneStoreMode = false;
                activity.saveNow();
                activity.message("Stored tablet scene " + (scene + 1));
            } else if (!engine.recallScene(scene, activity.settings().morphMs, now)) {
                activity.message("Scene slot is empty");
            }
        } else if (action >= ACTION_HARDWARE_SCENE && action < ACTION_HARDWARE_SCENE + 3) {
            activity.sendHardwareScene(action - ACTION_HARDWARE_SCENE);
        } else if (action == ACTION_CHANNEL_DOWN) {
            activity.setMidiChannel(Math.floorMod(activity.settings().midiChannel - 1, 16));
        } else if (action == ACTION_CHANNEL_UP) {
            activity.setMidiChannel((activity.settings().midiChannel + 1) % 16);
        } else if (action == ACTION_PUSH) {
            if (!pushArmed) {
                pushArmed = true;
            } else {
                pushArmed = false;
                engine.pushState(now);
                activity.message("Tablet state sent to L6");
            }
        } else if (action == ACTION_RESCAN) {
            activity.rescanMidi();
        }
    }

    private void panel(Canvas canvas, RectF rect, String title) {
        fill(canvas, rect, PANEL);
        stroke(canvas, rect, BORDER, 1);
        fill(canvas, new RectF(rect.left, rect.top, rect.right, rect.top + 30), HEADER);
        fill(canvas, new RectF(rect.left, rect.top, rect.right, rect.top + 2), ACCENT);
        text(canvas, title, rect.left + 9, rect.top + 21, 11, LABEL, Paint.Align.LEFT);
    }

    private void button(Canvas canvas, RectF rect, String label, boolean activeState, int action) {
        coloredButton(canvas, rect, label, activeState, action,
                Color.rgb(61, 75, 82), ACCENT);
    }

    private void coloredButton(Canvas canvas, RectF rect, String label, boolean activeState,
                               int action, int activeFill, int activeBorder) {
        boolean pressed = actionPressed(action);
        int fillColor = pressed ? activeBorder : activeState ? activeFill : HEADER;
        int borderColor = pressed ? TITLE : activeState ? activeBorder : BORDER;
        int textColor = pressed ? BACKGROUND : activeState ? TITLE : LABEL;
        fill(canvas, rect, fillColor);
        stroke(canvas, rect, borderColor, pressed ? 3 : activeState ? 2 : 1);
        text(canvas, label, rect.centerX(), rect.centerY() + (pressed ? 7 : 5), 11,
                textColor, Paint.Align.CENTER);
        hits.add(new Hit(rect, HIT_BUTTON, action));
    }

    private void horizontalSlider(Canvas canvas, RectF rect, int parameter, int value, String display) {
        drawHorizontalTrack(canvas, rect, value / 127f, display);
        hits.add(new Hit(rect, HIT_PARAMETER_H, parameter));
    }

    private void verticalSlider(Canvas canvas, RectF rect, int parameter, int value, String display) {
        drawVerticalTrack(canvas, rect, value / 127f, display);
        hits.add(new Hit(rect, HIT_PARAMETER_V, parameter));
    }

    private void motionVerticalSlider(Canvas canvas, RectF rect, int parameter,
                                      int value, String display) {
        drawVerticalTrack(canvas, rect, value / 127f, display);
        hits.add(new Hit(rect, HIT_MOTION_FADER, parameter));
    }

    private void stereoAuxMotionSlider(Canvas canvas, RectF rect, int pair,
                                       int value, String display) {
        drawVerticalTrack(canvas, rect, value / 127f, display);
        hits.add(new Hit(rect, HIT_STEREO_AUX_MOTION, pair));
    }

    private void macroHorizontal(Canvas canvas, RectF rect, int value, int kind, int argument) {
        drawHorizontalTrack(canvas, rect, value / 127f, Integer.toString(value));
        hits.add(new Hit(rect, kind, argument));
    }

    private void macroHorizontalNormalized(Canvas canvas, RectF rect, float value, int kind, int argument) {
        drawHorizontalTrack(canvas, rect, Math.max(0, Math.min(1, value)), "");
        hits.add(new Hit(rect, kind, argument));
    }

    private void macroVertical(Canvas canvas, RectF rect, int value, int kind, int argument) {
        drawVerticalTrack(canvas, rect, value / 127f, Integer.toString(value));
        hits.add(new Hit(rect, kind, argument));
    }

    private void drawHorizontalTrack(Canvas canvas, RectF rect, float normalized, String display) {
        fill(canvas, rect, Color.rgb(20, 22, 25));
        stroke(canvas, rect, BORDER, 1);
        float centerY = rect.centerY();
        fill(canvas, new RectF(rect.left + 10, centerY - 2, rect.right - 10, centerY + 2), TRACK);
        float x = rect.left + 10 + normalized * Math.max(1, rect.width() - 20);
        fill(canvas, new RectF(x - 5, rect.top + 5, x + 5, rect.bottom - 5), ACCENT);
        if (!display.isEmpty()) text(canvas, display, rect.right - 9, rect.top + 15,
                10, VALUE, Paint.Align.RIGHT);
    }

    private void drawVerticalTrack(Canvas canvas, RectF rect, float normalized, String display) {
        fill(canvas, rect, Color.rgb(20, 22, 25));
        stroke(canvas, rect, BORDER, 1);
        float centerX = rect.centerX();
        fill(canvas, new RectF(centerX - 2, rect.top + 10, centerX + 2, rect.bottom - 10), TRACK);
        float y = rect.bottom - 10 - normalized * Math.max(1, rect.height() - 20);
        fill(canvas, new RectF(rect.left + 5, y - 5, rect.right - 5, y + 5), ACCENT);
        if (!display.isEmpty()) text(canvas, display, rect.centerX(), rect.bottom - 14,
                10, VALUE, Paint.Align.CENTER);
    }

    private Hit hitAt(float x, float y) {
        for (int index = hits.size() - 1; index >= 0; --index) {
            if (hits.get(index).bounds.contains(x, y)) return hits.get(index);
        }
        return null;
    }

    private void cancelActiveTouches(long now) {
        for (int index = 0; index < activeHits.size(); ++index) {
            Hit hit = activeHits.valueAt(index);
            if (hit.kind == HIT_STEREO_AUX_MOTION) {
                engine.endStereoAuxTouch(hit.argument, now);
            } else if (hit.kind == HIT_PARAMETER_H || hit.kind == HIT_PARAMETER_V
                    || hit.kind == HIT_MOTION_FADER) {
                engine.endTouch(hit.argument, now);
            }
        }
        activeHits.clear();
    }

    private boolean actionPressed(int action) {
        for (int index = 0; index < activeHits.size(); ++index) {
            Hit hit = activeHits.valueAt(index);
            if (hit.kind == HIT_BUTTON && hit.argument == action) return true;
        }
        return false;
    }

    private void selectMotionTarget(int parameter) {
        activity.settings().motionTarget = parameter;
        if (engine.motionMode(parameter) != L6Engine.MOTION_LFO) return;
        for (int slot = 0; slot < L6Engine.LFO_SLOTS; ++slot) {
            if (engine.lfo(slot).target == parameter) {
                activity.settings().selectedLfo = slot;
                break;
            }
        }
    }

    private float designX(float x) {
        return x * DESIGN_WIDTH / Math.max(1, getWidth());
    }

    private float designY(float y) {
        return y * DESIGN_HEIGHT / Math.max(1, getHeight());
    }

    private static int horizontalValue(RectF rect, float x) {
        return L6Parameters.clamp(Math.round(normalizedX(rect, x) * 127));
    }

    private static int verticalValue(RectF rect, float y) {
        float normalized = 1f - (y - rect.top) / Math.max(1, rect.height());
        return L6Parameters.clamp(Math.round(Math.max(0, Math.min(1, normalized)) * 127));
    }

    private static float normalizedX(RectF rect, float x) {
        return Math.max(0, Math.min(1, (x - rect.left) / Math.max(1, rect.width())));
    }

    private static int nextStereoChannel(int channel) {
        return 2 + Math.floorMod(channel - 2 + 1, 4);
    }

    private static int nextContinuous(int parameter, int direction) {
        int result = parameter;
        do {
            result = Math.floorMod(result + direction, L6Parameters.COUNT);
        } while (!L6Parameters.isContinuous(result));
        return result;
    }

    private static String balanceText(int value) {
        if (value == 64) return "CENTER";
        return value < 64 ? "A1 " + (64 - value) : "A2 " + (value - 64);
    }

    private static String automationDescription(int state) {
        switch (state) {
            case L6Engine.AUTOMATION_ARMED:
                return "ARMED — TOUCH THE TARGET";
            case L6Engine.AUTOMATION_RECORDING:
                return "RECORDING TOUCH MOVEMENT";
            case L6Engine.AUTOMATION_PLAYING:
                return "LOOP PLAYING";
            default:
                return "AUTOMATION OFF";
        }
    }

    private static String automationShort(int state) {
        switch (state) {
            case L6Engine.AUTOMATION_ARMED:
                return "ARMED";
            case L6Engine.AUTOMATION_RECORDING:
                return "RECORDING";
            case L6Engine.AUTOMATION_PLAYING:
                return "PLAYING";
            default:
                return "MANUAL";
        }
    }

    private static String lfoShape(int shape) {
        switch (shape) {
            case L6Engine.LFO_TRIANGLE:
                return "TRIANGLE";
            case L6Engine.LFO_SQUARE:
                return "SQUARE";
            case L6Engine.LFO_SAW:
                return "SAW";
            default:
                return "SINE";
        }
    }

    private static String lfoMode(int mode) {
        switch (mode) {
            case L6Engine.LFO_POSITIVE:
                return "POSITIVE";
            case L6Engine.LFO_NEGATIVE:
                return "NEGATIVE";
            default:
                return "BIPOLAR";
        }
    }

    private static String lfoRange(int range) {
        return range == L6Engine.LFO_RANGE_FULL ? "FULL RANGE" : "OFFSET";
    }

    private static String morphText(long milliseconds) {
        if (milliseconds == 0) return "CUT";
        return String.format(Locale.US, "%.2f s", milliseconds / 1000.0);
    }

    private void fill(Canvas canvas, RectF rect, int color) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        canvas.drawRect(rect, paint);
    }

    private void stroke(Canvas canvas, RectF rect, int color, float width) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(width);
        paint.setColor(color);
        canvas.drawRect(rect, paint);
    }

    private void text(Canvas canvas, String text, float x, float y, float size, int color,
                      Paint.Align alignment) {
        paint.setStyle(Paint.Style.FILL);
        paint.setTypeface(typeface);
        paint.setTextSize(size);
        paint.setTextAlign(alignment);
        paint.setColor(color);
        canvas.drawText(text, x, y, paint);
    }
}
