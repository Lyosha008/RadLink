package org.Lyosha008.radlink;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

import java.util.AbstractMap.SimpleEntry;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Mod.EventBusSubscriber(modid = Radlink.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public class ClientKeyListener {
    private ClientKeyListener() {}

    private static final Map<String, Boolean> lastState = new HashMap<>();

    private static final List<Map.Entry<Integer, String>> KEY_LIST = new ArrayList<>();

    static {
        addKey(InputConstants.KEY_A, "a");
        addKey(InputConstants.KEY_B, "b");
        addKey(InputConstants.KEY_C, "c");
        addKey(InputConstants.KEY_D, "d");
        addKey(InputConstants.KEY_E, "e");
        addKey(InputConstants.KEY_F, "f");
        addKey(InputConstants.KEY_G, "g");
        addKey(InputConstants.KEY_H, "h");
        addKey(InputConstants.KEY_I, "i");
        addKey(InputConstants.KEY_J, "j");
        addKey(InputConstants.KEY_K, "k");
        addKey(InputConstants.KEY_L, "l");
        addKey(InputConstants.KEY_M, "m");
        addKey(InputConstants.KEY_N, "n");
        addKey(InputConstants.KEY_O, "o");
        addKey(InputConstants.KEY_P, "p");
        addKey(InputConstants.KEY_Q, "q");
        addKey(InputConstants.KEY_R, "r");
        addKey(InputConstants.KEY_S, "s");
        addKey(InputConstants.KEY_T, "t");
        addKey(InputConstants.KEY_U, "u");
        addKey(InputConstants.KEY_V, "v");
        addKey(InputConstants.KEY_W, "w");
        addKey(InputConstants.KEY_X, "x");
        addKey(InputConstants.KEY_Y, "y");
        addKey(InputConstants.KEY_Z, "z");
        addKey(InputConstants.KEY_0, "0");
        addKey(InputConstants.KEY_1, "1");
        addKey(InputConstants.KEY_2, "2");
        addKey(InputConstants.KEY_3, "3");
        addKey(InputConstants.KEY_4, "4");
        addKey(InputConstants.KEY_5, "5");
        addKey(InputConstants.KEY_6, "6");
        addKey(InputConstants.KEY_7, "7");
        addKey(InputConstants.KEY_8, "8");
        addKey(InputConstants.KEY_9, "9");
        addKey(InputConstants.KEY_LCONTROL, "left_control");
        addKey(InputConstants.KEY_RCONTROL, "right_control");
        addKey(GLFW.GLFW_KEY_LEFT_SHIFT, "left_shift");
        addKey(GLFW.GLFW_KEY_RIGHT_SHIFT, "right_shift");
        addKey(InputConstants.KEY_LALT, "left_alt");
        addKey(InputConstants.KEY_RALT, "right_alt");
        addKey(GLFW.GLFW_KEY_LEFT_SUPER, "left_super");
        addKey(GLFW.GLFW_KEY_RIGHT_SUPER, "right_super");
        addKey(InputConstants.KEY_TAB, "tab");
        addKey(InputConstants.KEY_CAPSLOCK, "caps_lock");

        for (int i = 1; i <= 25; i++) {
            addKey(GLFW.GLFW_KEY_F1 + i - 1, "f" + i);
        }

        addKey(GLFW.GLFW_KEY_ESCAPE, "escape");
        addKey(GLFW.GLFW_KEY_ENTER, "enter");
        addKey(GLFW.GLFW_KEY_SPACE, "space");
        addKey(GLFW.GLFW_KEY_BACKSPACE, "backspace");
        addKey(GLFW.GLFW_KEY_INSERT, "insert");
        addKey(GLFW.GLFW_KEY_DELETE, "delete");
        addKey(GLFW.GLFW_KEY_RIGHT, "right");
        addKey(GLFW.GLFW_KEY_LEFT, "left");
        addKey(GLFW.GLFW_KEY_DOWN, "down");
        addKey(GLFW.GLFW_KEY_UP, "up");
        addKey(GLFW.GLFW_KEY_PAGE_UP, "page_up");
        addKey(GLFW.GLFW_KEY_PAGE_DOWN, "page_down");
        addKey(GLFW.GLFW_KEY_HOME, "home");
        addKey(GLFW.GLFW_KEY_END, "end");
        addKey(GLFW.GLFW_KEY_PRINT_SCREEN, "print_screen");
        addKey(GLFW.GLFW_KEY_SCROLL_LOCK, "scroll_lock");
        addKey(GLFW.GLFW_KEY_PAUSE, "pause");
        addKey(GLFW.GLFW_KEY_NUM_LOCK, "num_lock");
        addKey(GLFW.GLFW_KEY_MENU, "menu");

        addKey(GLFW.GLFW_KEY_APOSTROPHE, "apostrophe");
        addKey(GLFW.GLFW_KEY_COMMA, "comma");
        addKey(GLFW.GLFW_KEY_MINUS, "minus");
        addKey(GLFW.GLFW_KEY_PERIOD, "period");
        addKey(GLFW.GLFW_KEY_SLASH, "slash");
        addKey(GLFW.GLFW_KEY_SEMICOLON, "semicolon");
        addKey(GLFW.GLFW_KEY_EQUAL, "equal");
        addKey(GLFW.GLFW_KEY_LEFT_BRACKET, "left_bracket");
        addKey(GLFW.GLFW_KEY_BACKSLASH, "backslash");
        addKey(GLFW.GLFW_KEY_RIGHT_BRACKET, "right_bracket");
        addKey(GLFW.GLFW_KEY_GRAVE_ACCENT, "grave_accent");
        addKey(GLFW.GLFW_KEY_WORLD_1, "world_1");
        addKey(GLFW.GLFW_KEY_WORLD_2, "world_2");

        for (int i = 0; i <= 9; i++) {
            addKey(GLFW.GLFW_KEY_KP_0 + i, "kp_" + i);
        }
        addKey(GLFW.GLFW_KEY_KP_DECIMAL, "kp_decimal");
        addKey(GLFW.GLFW_KEY_KP_DIVIDE, "kp_divide");
        addKey(GLFW.GLFW_KEY_KP_MULTIPLY, "kp_multiply");
        addKey(GLFW.GLFW_KEY_KP_SUBTRACT, "kp_subtract");
        addKey(GLFW.GLFW_KEY_KP_ADD, "kp_add");
        addKey(GLFW.GLFW_KEY_KP_ENTER, "kp_enter");
        addKey(GLFW.GLFW_KEY_KP_EQUAL, "kp_equal");
    }

    private static void addKey(int keyCode, String name) { KEY_LIST.add(new SimpleEntry<>(keyCode, name)); }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null) return;

        net.minecraft.client.player.Input input = mc.player.input;
        boolean controlPressed = false;
        boolean altPressed = false;
        boolean shiftPressed = false;
        boolean superPressed = false;

        for (Map.Entry<Integer, String> entry : KEY_LIST) {
            String name = entry.getValue();
            int keyCode = entry.getKey();
            boolean current = InputConstants.isKeyDown(mc.getWindow().getWindow(), keyCode);

            if ("left_control".equals(name) || "right_control".equals(name)) {
                controlPressed |= current;
            }
            if ("left_alt".equals(name) || "right_alt".equals(name)) {
                altPressed |= current;
            }
            if ("left_shift".equals(name) || "right_shift".equals(name)) {
                shiftPressed |= current;
            }
            if ("left_super".equals(name) || "right_super".equals(name)) {
                superPressed |= current;
            }

            if (!"control".equals(name) && !"alt".equals(name) && !"shift".equals(name) && !"super".equals(name)) {
                sendIfChanged(name, current);
            }
        }

        sendIfChanged("control", controlPressed);
        sendIfChanged("alt", altPressed);
        sendIfChanged("shift", shiftPressed);
        sendIfChanged("super", superPressed);
    }

    private static void sendIfChanged(String key, boolean pressed) {
        String normalized = key.toLowerCase();
        Boolean previous = lastState.get(normalized);
        if (previous == null || previous != pressed) {
            lastState.put(normalized, pressed);
            RadlinkNetwork.sendKeyPressToServer(normalized, pressed);
        }
    }

    @SubscribeEvent
    public static void onMouseButton(InputEvent.MouseButton.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null || event.getButton() < 0 || event.getButton() > 7) return;

        String button = "m" + (event.getButton() + 1);
        sendIfChanged(button, event.getAction() == GLFW.GLFW_PRESS);
    }

    @SubscribeEvent
    public static void onMouseScroll(InputEvent.MouseScrollingEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null) return;

        double deltaY = getScrollDelta(event, "getDeltaY", "getScrollDelta");
        double deltaX = getScrollDelta(event, "getDeltaX");
        if (deltaY > 0) RadlinkNetwork.sendKeyPressToServer("scroll_up", true);
        if (deltaY < 0) RadlinkNetwork.sendKeyPressToServer("scroll_down", true);
        if (deltaX > 0) RadlinkNetwork.sendKeyPressToServer("scroll_right", true);
        if (deltaX < 0) RadlinkNetwork.sendKeyPressToServer("scroll_left", true);
    }

    private static double getScrollDelta(InputEvent.MouseScrollingEvent event, String... methodNames) {
        for (String methodName : methodNames) {
            try {
                return ((Number) event.getClass().getMethod(methodName).invoke(event)).doubleValue();
            } catch (ReflectiveOperationException ignored) {
            }
        }
        return 0;
    }

    @SubscribeEvent
    public static void onScreenOpen(ScreenEvent.Init.Pre event) {
        resetAllKeys();
    }

    private static void resetAllKeys() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        for (String key : lastState.keySet()) {
            Boolean state = lastState.get(key);
            if (state != null && state) {
                lastState.put(key, false);
                RadlinkNetwork.sendKeyPressToServer(key, false);
            }
        }
    }
}
