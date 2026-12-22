package com.shatyuka.zhiliao.hooks;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.content.res.XmlResourceParser;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import com.shatyuka.zhiliao.Helper;
import com.shatyuka.zhiliao.R;

import org.xmlpull.v1.XmlPullParser;

import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.Random;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XC_MethodReplacement;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

@SuppressWarnings("deprecation")
public class ZhihuPreference implements IHook {
    final static String modulePackage = "com.shatyuka.zhiliao";

    private static Object preference_zhiliao;

    private static int version_click = 0;
    private static int author_click = 0;

    private static int settings_res_id = 0;
    private static int debug_res_id = 0;
    private static int preference_seekbar_res_id = 0;

    static Class<?> SettingsFragment;
    static Class<?> DebugFragment;
    static Class<?> Preference;
    static Class<?> SwitchPreference;
    static Class<?> OnPreferenceChangeListener;
    static Class<?> OnPreferenceClickListener;
    static Class<?> PreferenceFragmentCompat;
    static Class<?> PreferenceManager;
    static Class<?> PreferenceInflater;
    static Class<?> PageInfoType;
    static Class<?> ZHIntent;
    static Class<?> MainActivity;
    static Class<?> BasePreferenceFragment;
    static Class<?> PreferenceGroup;
    static Class<?> EditTextPreference;
    static Class<?> SeekBarPreference;
    static Class<?> OnSeekBarChangeListener;
    static Class<?> ListPreference;
    static Class<?> TooltipCompat;

    static Method findPreference;
    static Method setSummary;
    static Method setIcon;
    static Method setVisible;
    static Method getKey;
    static Method setChecked;
    static Method setOnPreferenceChangeListener;
    static Method setOnPreferenceClickListener;
    static Method setSharedPreferencesName;
    static Method getContext;
    static Method getText;
    static Method addPreferencesFromResource;
    static Method addPreferencesFromResourceAlt;
    static Method inflate;
    static Method setTooltipText;
    static Method startFragment;

    static Field SeekBarPreference_mMin;
    static Field SeekBarPreference_mSeekBarValueTextView;
    static Field OnSeekBarChangeListener_seekBarPreferenceInstance;
    static Field ListPreference_mEntries;
    static Field ListPreference_mEntryValues;

    static Constructor<?> ZHIntent_ctor;

    // Resolved in init() so hook() never re-looks them up by obfuscated name
    // (a missing lookup there would surface as an NPE instead of an init failure).
    static Method inflateByResource;
    static Method baseInitMethod;
    static Method debugOnPreferenceChangeMethod;
    static Method editTextSetTextMethod;
    static Method seekBarProgressMethod;

    static String getLayoutResId_MethodName;
    static String getResourceId_MethodName;
    static String onCreate_MethodName;
    static String onPreferenceClick_MethodName;

    @Override
    public String getName() {
        return "设置页面";
    }

    @Override
    public void init(ClassLoader classLoader) throws Throwable {
        SettingsFragment = classLoader.loadClass("com.zhihu.android.app.ui.fragment.preference.SettingsFragment");
        DebugFragment = classLoader.loadClass("com.zhihu.android.app.ui.fragment.DebugFragment");
        Preference = classLoader.loadClass("androidx.preference.Preference");
        SwitchPreference = classLoader.loadClass("com.zhihu.android.app.ui.widget.SwitchPreference");
        // Listener interfaces are identified by their method signature, not by
        // inner-class letter: (Preference, Object) -> boolean is the change
        // listener, (Preference) -> boolean is the click listener. The letters
        // ($c/$d in 6.x-8.x, $d/$e in 11.20) differ per build.
        OnPreferenceChangeListener = findPreferenceListenerInterface(Preference, true);
        OnPreferenceClickListener = findPreferenceListenerInterface(Preference, false);
        PageInfoType = classLoader.loadClass("com.zhihu.android.data.analytics.PageInfoType");
        ZHIntent = classLoader.loadClass("com.zhihu.android.answer.entrance.AnswerPagerEntance").getMethod("buildIntent", long.class).getReturnType();
        MainActivity = classLoader.loadClass("com.zhihu.android.app.ui.activity.MainActivity");
        BasePreferenceFragment = classLoader.loadClass("com.zhihu.android.app.ui.fragment.BasePreferenceFragment");
        PreferenceGroup = classLoader.loadClass("androidx.preference.PreferenceGroup");
        EditTextPreference = classLoader.loadClass("androidx.preference.EditTextPreference");
        SeekBarPreference = classLoader.loadClass("androidx.preference.SeekBarPreference");
        ListPreference = classLoader.loadClass("androidx.preference.ListPreference");
        TooltipCompat = classLoader.loadClass("androidx.appcompat.widget.TooltipCompat");

        // The PreferenceFragmentCompat / PreferenceManager / PreferenceInflater
        // triple sits at different obfuscated package letters per build
        // (g/j/i in 6.x and 11.20, f/i/h in 8.x, h/k/j in 11.19). The same
        // letter points at a different class in different builds, so pick
        // the first triple that structurally provides every operation this
        // hook needs instead of hard-coding one build's letters.
        Class<?>[] triplet = resolvePreferenceTriplet(classLoader);
        PreferenceFragmentCompat = triplet[0];
        PreferenceManager = triplet[1];
        PreferenceInflater = triplet[2];

        // findPreference: (CharSequence) -> Preference, declared on the
        // fragment-compat superclass chain (a in 6.x-8.x, R3 in 11.20).
        findPreference = findMethodByParams(BasePreferenceFragment, new Class<?>[]{CharSequence.class}, Preference, false);
        if (findPreference == null) {
            throw new NoSuchMethodException("findPreference (CharSequence) -> Preference in " + BasePreferenceFragment.getName() + " hierarchy");
        }
        // setSummary: void (CharSequence|String). a in 6.x-8.x, V0(CharSequence)
        // in 11.20 (writes the summary field; the int overload U0 delegates to it),
        // B0(CharSequence) in intermediate builds, C0(CharSequence) in 11.19
        // (writes the same summary field; E0 in 11.19 / X0 in 11.20 writes
        // the title field instead, so the CharSequence name alone is not
        // enough -- each build's summary setter is the one whose int
        // overload delegates to it: B0 in 11.19, U0 in 11.20).
        setSummary = findMethodByNameCandidates(Preference, new String[]{"a", "V0", "C0", "B0"},
                new Class<?>[]{CharSequence.class}, void.class, "setSummary(CharSequence)");
        if (setSummary == null) {
            setSummary = findMethodByNameCandidates(Preference, new String[]{"B0", "V0"},
                    new Class<?>[]{String.class}, void.class, "setSummary(String)");
        }
        if (setSummary == null) {
            throw new NoSuchMethodException("setSummary(CharSequence|String) on " + Preference.getName());
        }
        // setIcon: void (Drawable). a in 6.x-8.x, G0 in 11.20, s0 in 11.19,
        // r0 intermediate. Only one Drawable setter exists per build.
        setIcon = findMethodByNameCandidates(Preference, new String[]{"a", "G0", "s0", "r0"},
                new Class<?>[]{Drawable.class}, void.class, "setIcon(Drawable)");
        if (setIcon == null) {
            throw new NoSuchMethodException("setIcon(Drawable) on " + Preference.getName());
        }
        // setVisible: void (boolean). c in 6.x-8.x, Z0 in 11.20 (writes the
        // visible flag and notifies the hierarchy), E0(boolean) intermediate.
        // F0 in 11.19 is the same final setter: writes the visible flag and
        // notifies the hierarchy through the Preference$c listener.
        setVisible = findMethodByNameCandidates(Preference, new String[]{"c", "Z0", "F0", "E0"},
                new Class<?>[]{boolean.class}, void.class, "setVisible(boolean)");
        if (setVisible == null) {
            throw new NoSuchMethodException("setVisible(boolean) on " + Preference.getName());
        }
        // getKey: () -> String returning the key field (the String set from
        // the key attribute in the constructor). C in 6.x-8.x, r in 11.20,
        // p in 11.19. The other no-arg String getters return the dependency
        // (n in 11.20, m in 11.19) or the fragment name (k in 11.20), so
        // they stay last-resort candidates only; r/p must win first.
        getKey = findMethodByNameCandidates(Preference, new String[]{"C", "r", "p", "n", "k"},
                new Class<?>[0], String.class, "getKey()");
        if (getKey == null) {
            throw new NoSuchMethodException("getKey () -> String on " + Preference.getName());
        }
        // setChecked: void (boolean) on SwitchPreference/TwoStatePreference.
        // g in 6.x-8.x, l1 in 11.20 (writes the checked flag and syncs the
        // view), P0 in 11.19 (same behaviour; Q0 in 11.19 / m1 in 11.20
        // only writes the disabled-by-default flag), O0 intermediate.
        setChecked = findMethodByNameCandidates(SwitchPreference, new String[]{"g", "l1", "P0", "O0"},
                new Class<?>[]{boolean.class}, void.class, "setChecked(boolean)");
        if (setChecked == null) {
            throw new NoSuchMethodException("setChecked(boolean) on " + SwitchPreference.getName());
        }
        // getText: () -> String. i in 6.x-8.x, n1 in 11.20, S0 in 11.19,
        // R0 intermediate.
        getText = findMethodByNameCandidates(EditTextPreference, new String[]{"i", "n1", "S0", "R0"},
                new Class<?>[0], String.class, "getText()");
        if (getText == null) {
            throw new NoSuchMethodException("getText () -> String on " + EditTextPreference.getName());
        }
        // Layout-resource getter: () -> int returning the layout-resource
        // field. In 6.x-8.x this is v(), in 11.20 it is s() (v() there is
        // getOrder()), and in 11.19 it is r() (s() there is getOrder()).
        // All three are final no-arg int getters, and the rejected
        // candidates return other types (Intent/String), so trying r, s, v
        // in that order with a final-int check picks the right one per build.
        getResourceId_MethodName = findIntGetterName(Preference, new String[]{"r", "s", "v"});
        if (getResourceId_MethodName == null) {
            throw new NoSuchMethodException("getLayoutResId () -> int on " + Preference.getName());
        }

        getLayoutResId_MethodName = findAbstractMethodName(BasePreferenceFragment, int.class, "getLayoutResId");
        onCreate_MethodName = findAbstractMethodName(BasePreferenceFragment, void.class, "onCreate");

        setOnPreferenceChangeListener = findMethodByParams(Preference, new Class<?>[]{OnPreferenceChangeListener}, void.class, true);
        if (setOnPreferenceChangeListener == null) {
            throw new NoSuchMethodException("setOnPreferenceChangeListener(" + OnPreferenceChangeListener.getName() + ") on " + Preference.getName());
        }
        setOnPreferenceClickListener = findMethodByParams(Preference, new Class<?>[]{OnPreferenceClickListener}, void.class, true);
        if (setOnPreferenceClickListener == null) {
            throw new NoSuchMethodException("setOnPreferenceClickListener(" + OnPreferenceClickListener.getName() + ") on " + Preference.getName());
        }
        // setSharedPreferencesName: void (String). a in 6.x-8.x, t in 11.20.
        setSharedPreferencesName = findMethodByNameCandidates(PreferenceManager, new String[]{"a", "t"},
                new Class<?>[]{String.class}, void.class, "setSharedPreferencesName(String)");
        if (setSharedPreferencesName == null) {
            setSharedPreferencesName = findMethodByParams(PreferenceManager, new Class<?>[]{String.class}, void.class, true);
        }
        if (setSharedPreferencesName == null) {
            throw new NoSuchMethodException("setSharedPreferencesName(String) on " + PreferenceManager.getName());
        }
        // addPreferencesFromResource: void (int). "b" is the name in 6.x-8.x
        // (their g/f also declare a second void(int) method, which the old
        // code only used as an Alt when "b" was absent, so Alt stays null
        // whenever "b" resolves); Yh in 11.20. Any other void(int) method is
        // the Alt overload when "b" does not exist.
        addPreferencesFromResource = findMethodByNameCandidates(PreferenceFragmentCompat, new String[]{"b"},
                new Class<?>[]{int.class}, void.class, "addPreferencesFromResource(int)");
        if (addPreferencesFromResource == null) {
            java.util.List<Method> intMethods = collectMethodsByParams(PreferenceFragmentCompat, new Class<?>[]{int.class}, void.class);
            if (intMethods.isEmpty()) {
                throw new NoSuchMethodException("addPreferencesFromResource(int) on " + PreferenceFragmentCompat.getName());
            }
            addPreferencesFromResource = intMethods.get(0);
            addPreferencesFromResourceAlt = intMethods.size() > 1 ? intMethods.get(1) : null;
        } else {
            addPreferencesFromResourceAlt = null;
        }
        // PreferenceInflater.inflate: (XmlPullParser, PreferenceGroup) -> Preference
        // and (int, PreferenceGroup) -> Preference. a in 6.x-8.x, e/d in 11.20.
        inflate = findMethodByParams(PreferenceInflater, new Class<?>[]{XmlPullParser.class, PreferenceGroup}, Preference, true);
        if (inflate == null) {
            throw new NoSuchMethodException("inflate(XmlPullParser, PreferenceGroup) on " + PreferenceInflater.getName());
        }
        inflateByResource = findMethodByParams(PreferenceInflater, new Class<?>[]{int.class, PreferenceGroup}, Preference, true);
        if (inflateByResource == null) {
            throw new NoSuchMethodException("inflate(int, PreferenceGroup) on " + PreferenceInflater.getName());
        }
        getContext = BasePreferenceFragment.getMethod("getContext");
        setTooltipText = TooltipCompat.getMethod("setTooltipText", View.class, CharSequence.class);
        startFragment = findMethodByParams(BasePreferenceFragment, new Class<?>[]{ZHIntent}, void.class, false);
        if (startFragment == null) {
            throw new NoSuchMethodException("startFragment(" + ZHIntent.getName() + ") on " + BasePreferenceFragment.getName());
        }
        baseInitMethod = findMethodByParams(BasePreferenceFragment, new Class<?>[]{Bundle.class, String.class}, void.class, true);
        if (baseInitMethod == null) {
            throw new NoSuchMethodException("BasePreferenceFragment init (Bundle, String)");
        }
        debugOnPreferenceChangeMethod = findMethodByParams(DebugFragment, new Class<?>[]{Preference, Object.class}, boolean.class, true);
        if (debugOnPreferenceChangeMethod == null) {
            throw new NoSuchMethodException("DebugFragment onPreferenceChange (Preference, Object)");
        }
        editTextSetTextMethod = findMethodByParams(EditTextPreference, new Class<?>[]{String.class}, void.class, true);
        if (editTextSetTextMethod == null) {
            throw new NoSuchMethodException("EditTextPreference setText(String)");
        }
        seekBarProgressMethod = findMethodByParams(SeekBarPreference, new Class<?>[]{int.class, boolean.class}, void.class, true);
        if (seekBarProgressMethod == null) {
            throw new NoSuchMethodException("SeekBarPreference onProgressChanged (int, boolean)");
        }

        // SeekBarPreference mMin: int field "b" in 6.x-8.x, "Y" in 11.20
        // (clamped against in the private (int, boolean) progress method).
        SeekBarPreference_mMin = null;
        for (String name : new String[]{"b", "Y"}) {
            try {
                Field candidate = SeekBarPreference.getDeclaredField(name);
                if (candidate.getType() == int.class) {
                    SeekBarPreference_mMin = candidate;
                    break;
                }
            } catch (NoSuchFieldException ignored) {
                // try the next candidate name
            }
        }
        if (SeekBarPreference_mMin == null) {
            throw new NoSuchFieldException("SeekBarPreference mMin (int field 'b' or 'Y')");
        }
        SeekBarPreference_mMin.setAccessible(true);
        // The value TextView is the only TextView field in both generations.
        SeekBarPreference_mSeekBarValueTextView = Helper.findFieldByType(SeekBarPreference, TextView.class);
        if (SeekBarPreference_mSeekBarValueTextView == null) {
            throw new NoSuchFieldException("SeekBarPreference mSeekBarValueTextView (TextView field)");
        }
        SeekBarPreference_mSeekBarValueTextView.setAccessible(true);
        // The OnSeekBarChangeListener is the inner class implementing
        // SeekBar.OnSeekBarChangeListener and holding a SeekBarPreference
        // reference ($1 in 6.x-8.x, $a in 11.20; $b is the OnKeyListener).
        OnSeekBarChangeListener = findSeekBarChangeListenerClass(SeekBarPreference);
        OnSeekBarChangeListener_seekBarPreferenceInstance = Helper.findFieldByType(OnSeekBarChangeListener, SeekBarPreference);
        if (OnSeekBarChangeListener_seekBarPreferenceInstance == null) {
            throw new NoSuchFieldException("OnSeekBarChangeListener SeekBarPreference instance field");
        }
        OnSeekBarChangeListener_seekBarPreferenceInstance.setAccessible(true);
        // ListPreference entries / entryValues: the two CharSequence[] fields,
        // in declaration order (a/b in 6.x-8.x, d0/e0 in 11.20).
        Field[] charSequenceArrays = Arrays.stream(ListPreference.getDeclaredFields())
                .filter(field -> field.getType() == CharSequence[].class).toArray(Field[]::new);
        if (charSequenceArrays.length < 2) {
            throw new NoSuchFieldException("ListPreference mEntries/mEntryValues (CharSequence[] fields)");
        }
        ListPreference_mEntries = charSequenceArrays[0];
        ListPreference_mEntries.setAccessible(true);
        ListPreference_mEntryValues = charSequenceArrays[1];
        ListPreference_mEntryValues.setAccessible(true);

        ZHIntent_ctor = ZHIntent.getConstructor(Class.class, Bundle.class, String.class, Array.newInstance(PageInfoType, 0).getClass());
        Method onPreferenceClick = findMethodByParams(OnPreferenceClickListener, new Class<?>[]{Preference}, boolean.class, true);
        if (onPreferenceClick == null) {
            throw new NoSuchMethodException("onPreferenceClick (Preference) on " + OnPreferenceClickListener.getName());
        }
        onPreferenceClick_MethodName = onPreferenceClick.getName();
    }

    /** First candidate name whose public method matches the signature, or null. */
    private static Method findMethodByNameCandidates(Class<?> clazz, String[] names, Class<?>[] params, Class<?> returnType, String description) {
        for (String name : names) {
            try {
                Method method = clazz.getMethod(name, params);
                if (returnType == void.class ? method.getReturnType() == void.class
                        : returnType.isAssignableFrom(method.getReturnType())) {
                    return method;
                }
            } catch (NoSuchMethodException ignored) {
                // try the next candidate name
            }
        }
        return null;
    }

    /** Name of the first candidate that is a public no-arg int method, or null.
     *  Final int getters are preferred: the layout-resource getter is final
     *  in every build, while e.g. getOrder() is not. */
    private static String findIntGetterName(Class<?> clazz, String[] names) {
        for (String name : names) {
            try {
                Method method = clazz.getMethod(name);
                if (method.getReturnType() == int.class && Modifier.isFinal(method.getModifiers())) {
                    return name;
                }
            } catch (NoSuchMethodException ignored) {
                // try the next candidate name
            }
        }
        for (String name : names) {
            try {
                if (clazz.getMethod(name).getReturnType() == int.class) {
                    return name;
                }
            } catch (NoSuchMethodException ignored) {
                // try the next candidate name
            }
        }
        return null;
    }

    /** Name of the unique abstract no-arg method with the given return type. */
    private static String findAbstractMethodName(Class<?> clazz, Class<?> returnType, String description) throws NoSuchMethodException {
        return Arrays.stream(clazz.getDeclaredMethods())
                .filter(method -> Modifier.isAbstract(method.getModifiers())
                        && method.getReturnType() == returnType
                        && method.getParameterCount() == 0).findFirst()
                .map(Method::getName)
                .orElseThrow(() -> new NoSuchMethodException("abstract " + description + " () -> " + returnType.getName() + " on " + clazz.getName()));
    }

    /** All methods matching parameter types and return type, name-sorted. */
    private static java.util.List<Method> collectMethodsByParams(Class<?> clazz, Class<?>[] params, Class<?> returnType) {
        java.util.List<Method> result = new java.util.ArrayList<>();
        for (Class<?> c = clazz; c != null && c != Object.class; c = c.getSuperclass()) {
            for (Method method : c.getDeclaredMethods()) {
                if (Arrays.equals(method.getParameterTypes(), params)
                        && (returnType == void.class ? method.getReturnType() == void.class
                        : returnType.isAssignableFrom(method.getReturnType()))
                        && !result.contains(method)) {
                    result.add(method);
                }
            }
        }
        result.sort(java.util.Comparator.comparing(Method::getName));
        return result;
    }

    /** First method matching parameter types and return type, or null. */
    private static Method findMethodByParams(Class<?> clazz, Class<?>[] params, Class<?> returnType, boolean declaredOnly) {
        if (declaredOnly) {
            for (Method method : clazz.getDeclaredMethods()) {
                if (Arrays.equals(method.getParameterTypes(), params)
                        && (returnType == void.class ? method.getReturnType() == void.class
                        : returnType.isAssignableFrom(method.getReturnType()))) {
                    return method;
                }
            }
            return null;
        }
        java.util.List<Method> found = collectMethodsByParams(clazz, params, returnType);
        return found.isEmpty() ? null : found.get(0);
    }

    /** Preference inner interface classified by its single abstract method. */
    private static Class<?> findPreferenceListenerInterface(Class<?> preference, boolean changeListener) throws ClassNotFoundException {
        // getDeclaredClasses() is empty for these jars (the InnerClasses
        // attribute does not list the listener interfaces), so enumerate the
        // inner-class letters and classify each candidate by method signature.
        java.util.List<Class<?>> candidates = new java.util.ArrayList<>(Arrays.asList(preference.getDeclaredClasses()));
        for (char letter = 'a'; letter <= 'h'; letter++) {
            try {
                candidates.add(Class.forName(preference.getName() + "$" + letter, false, preference.getClassLoader()));
            } catch (ClassNotFoundException ignored) {
                // letter not used in this build
            }
        }
        for (Class<?> inner : candidates) {
            if (!inner.isInterface()) {
                continue;
            }
            for (Method method : inner.getDeclaredMethods()) {
                if (!Modifier.isAbstract(method.getModifiers())) {
                    continue;
                }
                Class<?>[] params = method.getParameterTypes();
                if (changeListener && params.length == 2 && params[0] == preference
                        && params[1] == Object.class && method.getReturnType() == boolean.class) {
                    return inner;
                }
                if (!changeListener && params.length == 1 && params[0] == preference
                        && method.getReturnType() == boolean.class) {
                    return inner;
                }
            }
        }
        throw new ClassNotFoundException("Preference " + (changeListener ? "OnPreferenceChangeListener" : "OnPreferenceClickListener") + " interface in " + preference.getName());
    }

    /** First (fragment, manager, inflater) triple that structurally fits. */
    private static Class<?>[] resolvePreferenceTriplet(ClassLoader classLoader) throws ClassNotFoundException, NoSuchMethodException {
        String[][] candidates = {{"androidx.preference.g", "androidx.preference.j", "androidx.preference.i"},
                {"androidx.preference.f", "androidx.preference.i", "androidx.preference.h"},
                {"androidx.preference.h", "androidx.preference.k", "androidx.preference.j"}};
        ClassNotFoundException lastNotFound = null;
        for (String[] names : candidates) {
            try {
                Class<?> fragment = classLoader.loadClass(names[0]);
                Class<?> manager = classLoader.loadClass(names[1]);
                Class<?> inflater = classLoader.loadClass(names[2]);
                if (findMethodByParams(fragment, new Class<?>[]{CharSequence.class}, Preference, false) == null
                        || collectMethodsByParams(fragment, new Class<?>[]{int.class}, void.class).isEmpty()
                        || findMethodByParams(manager, new Class<?>[]{String.class}, void.class, true) == null
                        || findMethodByParams(manager, new Class<?>[]{CharSequence.class}, Preference, true) == null
                        || findMethodByParams(inflater, new Class<?>[]{XmlPullParser.class, PreferenceGroup}, Preference, true) == null
                        || findMethodByParams(inflater, new Class<?>[]{int.class, PreferenceGroup}, Preference, true) == null) {
                    continue;
                }
                return new Class<?>[]{fragment, manager, inflater};
            } catch (ClassNotFoundException e) {
                lastNotFound = e;
            }
        }
        if (lastNotFound != null) {
            throw lastNotFound;
        }
        throw new NoSuchMethodException("no androidx.preference fragment/manager/inflater triple provides findPreference/addPreferencesFromResource/setSharedPreferencesName/inflate");
    }

    /** Inner class implementing SeekBar.OnSeekBarChangeListener for a SeekBarPreference. */
    private static Class<?> findSeekBarChangeListenerClass(Class<?> seekBarPreference) throws ClassNotFoundException {
        for (Class<?> inner : seekBarPreference.getDeclaredClasses()) {
            if (SeekBar.OnSeekBarChangeListener.class.isAssignableFrom(inner)
                    && Helper.findFieldByType(inner, seekBarPreference) != null) {
                return inner;
            }
        }
        for (String name : new String[]{"$1", "$a", "$b"}) {
            try {
                Class<?> candidate = Class.forName(seekBarPreference.getName() + name, false, seekBarPreference.getClassLoader());
                if (SeekBar.OnSeekBarChangeListener.class.isAssignableFrom(candidate)
                        && Helper.findFieldByType(candidate, seekBarPreference) != null) {
                    return candidate;
                }
            } catch (ClassNotFoundException ignored) {
                // try the next candidate name
            }
        }
        throw new ClassNotFoundException("SeekBarPreference OnSeekBarChangeListener inner class in " + seekBarPreference.getName());
    }

    @Override
    public void hook() throws Throwable {
        XposedBridge.hookMethod(inflateByResource, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
                XmlResourceParser parser;
                int id = (int) param.args[0];
                if (id == 7355608)
                    parser = Helper.modRes.getXml(R.xml.settings);
                else if (id == debug_res_id)
                    parser = Helper.modRes.getXml(R.xml.preferences_zhihu);
                else
                    return;
                try {
                    param.setResult(inflate.invoke(param.thisObject, parser, param.args[1]));
                } finally {
                    parser.close();
                }
            }
        });

        XposedHelpers.findAndHookMethod(SettingsFragment, getLayoutResId_MethodName, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                settings_res_id = (int) param.getResult();
            }
        });
        XposedHelpers.findAndHookMethod(DebugFragment, getLayoutResId_MethodName, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                debug_res_id = (int) param.getResult();
            }
        });

        XposedBridge.hookMethod(addPreferencesFromResource, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
                if (((int) param.args[0]) == settings_res_id) {
                    addPreferencesFromResource.invoke(param.thisObject, 7355608);
                }
            }
        });
        if (addPreferencesFromResourceAlt != null) {
            XposedBridge.hookMethod(addPreferencesFromResourceAlt, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
                    if (((int) param.args[0]) == settings_res_id) {
                        addPreferencesFromResourceAlt.invoke(param.thisObject, 7355608);
                    }
                }
            });
        }

        XposedHelpers.findAndHookMethod(Preference, getResourceId_MethodName, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) throws Throwable {
                if ("seekbar_sensitivity".equals(getKey.invoke(param.thisObject))) {
                    preference_seekbar_res_id = (int) param.getResult();
                }
            }
        });

        XposedHelpers.findAndHookMethod(LayoutInflater.class, "inflate", int.class, ViewGroup.class, boolean.class, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                int id = (int) param.args[0];
                if (id == preference_seekbar_res_id) {
                    ViewGroup viewGroup = (ViewGroup) param.getResult();
                    final int _4dp = (int) (Helper.scale * 4 + 0.5);
                    final int _12dp = (int) (Helper.scale * 12 + 0.5);

                    View iconFrame = viewGroup.getChildAt(0);
                    iconFrame.setPadding(0, _4dp, _12dp, _4dp);

                    ViewGroup childViewGroup = (ViewGroup) viewGroup.getChildAt(1);
                    TextView title = (TextView) childViewGroup.getChildAt(0);
                    title.setTextColor(Helper.getDarkMode() ? 0xffd3d3d3 : 0xff444444);

                    TextView summary = (TextView) childViewGroup.getChildAt(1);
                    summary.setTextColor(Helper.getDarkMode() ? 0xff999999 : 0xff121212);
                    summary.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);

                    TextView seekbarValue = (TextView) ((ViewGroup) childViewGroup.getChildAt(2)).getChildAt(1);
                    seekbarValue.setTextColor(Helper.getDarkMode() ? 0xffd3d3d3 : 0xff444444);

                    View divideLine = LayoutInflater.from(Helper.context).inflate(Helper.modRes.getLayout(R.layout.layout_divide_line), viewGroup, false);
                    divideLine.setBackgroundColor(Helper.getDarkMode() ? 0xff1b1b1b : 0xffebebeb);
                    LinearLayout root = new LinearLayout(Helper.context);
                    {
                        ViewGroup.LayoutParams layoutParams = new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                        root.setOrientation(LinearLayout.VERTICAL);
                        root.setLayoutParams(layoutParams);
                        root.addView(viewGroup);
                        root.addView(divideLine);
                    }
                    param.setResult(root);
                }
            }
        });

        XposedHelpers.findAndHookMethod(SettingsFragment, "onCreate", Bundle.class, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) throws Throwable {
                Object thisObject = param.thisObject;
                preference_zhiliao = findPreference.invoke(thisObject, "preference_id_zhiliao");
                setSummary.invoke(preference_zhiliao, "当前版本 " + Helper.modRes.getString(R.string.app_version));
                setOnPreferenceClickListener.invoke(preference_zhiliao, thisObject);
            }
        });

        XposedHelpers.findAndHookMethod(SettingsFragment, onPreferenceClick_MethodName, Preference, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
                if (param.args[0] == preference_zhiliao) {
                    Object intent = ZHIntent_ctor.newInstance(DebugFragment, null, "SCREEN_NAME_NULL", Array.newInstance(PageInfoType, 0));
                    startFragment.invoke(param.thisObject, intent);
                    param.setResult(false);
                }
            }
        });
        XposedBridge.hookMethod(baseInitMethod, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
                if (param.thisObject.getClass() == DebugFragment) {
                    Field[] fields = PreferenceFragmentCompat.getDeclaredFields();
                    for (Field field : fields) {
                        if (field.getType() == PreferenceManager) {
                            field.setAccessible(true);
                            setSharedPreferencesName.invoke(field.get(param.thisObject), "zhiliao_preferences");
                            return;
                        }
                    }
                }
            }
        });
        XposedHelpers.findAndHookMethod(BasePreferenceFragment, "onViewCreated", View.class, Bundle.class, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) throws Throwable {
                if (param.thisObject.getClass() == DebugFragment) {
                    Field[] fields = BasePreferenceFragment.getDeclaredFields();
                    for (Field field : fields) {
                        if (field.getType().getName().equals("com.zhihu.android.app.ui.widget.SystemBar")) {
                            field.setAccessible(true);
                            Object systemBar = field.get(param.thisObject);
                            ViewGroup toolbar = (ViewGroup) systemBar.getClass().getMethod("getToolbar").invoke(systemBar);
                            toolbar.getClass().getMethod("setTitle", CharSequence.class).invoke(toolbar, "知了");

                            ImageView restart = new ImageView(Helper.context);
                            final int _48dp = (int) (Helper.scale * 48 + 0.5);
                            restart.setLayoutParams(new ViewGroup.MarginLayoutParams(_48dp, _48dp));
                            restart.setImageDrawable(Helper.modRes.getDrawable(R.drawable.ic_restart));
                            restart.setScaleType(ImageView.ScaleType.CENTER);
                            restart.setOnClickListener(v -> Helper.doRestart(Helper.context));
                            restart.setColorFilter(Helper.getDarkMode() ? 0xffd3d3d3 : 0xff646464);
                            setTooltipText.invoke(null, restart, "重启知乎");
                            ViewGroup actionMenuView = (ViewGroup) (toolbar.getChildAt(0));
                            actionMenuView.addView(restart);
                            break;
                        }
                    }
                }
            }
        });
        XposedHelpers.findAndHookMethod(DebugFragment, onCreate_MethodName, new XC_MethodReplacement() {
            @Override
            protected Object replaceHookedMethod(MethodHookParam param) throws Throwable {
                Object thisObject = param.thisObject;
                Object preference_version = findPreference.invoke(thisObject, "preference_version");
                Object preference_author = findPreference.invoke(thisObject, "preference_author");
                Object preference_help = findPreference.invoke(thisObject, "preference_help");
                Object preference_channel = findPreference.invoke(thisObject, "preference_channel");
                Object preference_telegram = findPreference.invoke(thisObject, "preference_telegram");
                Object preference_sourcecode = findPreference.invoke(thisObject, "preference_sourcecode");
                Object preference_donate = findPreference.invoke(thisObject, "preference_donate");
                Object preference_status = findPreference.invoke(thisObject, "preference_status");
                Object switch_externlink = findPreference.invoke(thisObject, "switch_externlink");
                Object switch_externlinkex = findPreference.invoke(thisObject, "switch_externlinkex");
                Object switch_tag = findPreference.invoke(thisObject, "switch_tag");
                Object switch_thirdpartylogin = findPreference.invoke(thisObject, "switch_thirdpartylogin");
                Object switch_autorefresh = findPreference.invoke(thisObject, "switch_autorefresh");
                Object switch_livebutton = findPreference.invoke(thisObject, "switch_livebutton");
                Object switch_reddot = findPreference.invoke(thisObject, "switch_reddot");
                Object switch_vipbanner = findPreference.invoke(thisObject, "switch_vipbanner");
                Object switch_vipnav = findPreference.invoke(thisObject, "switch_vipnav");
                Object switch_videonav = findPreference.invoke(thisObject, "switch_videonav");
                Object switch_friendnav = findPreference.invoke(thisObject, "switch_friendnav");
                Object switch_panelnav = findPreference.invoke(thisObject, "switch_panelnav");
                Object switch_findnav = findPreference.invoke(thisObject, "switch_findnav");
                Object switch_article = findPreference.invoke(thisObject, "switch_article");
                Object switch_navres = findPreference.invoke(thisObject, "switch_navres");
                Object switch_nipple = findPreference.invoke(thisObject, "switch_nipple");
                Object switch_horizontal = findPreference.invoke(thisObject, "switch_horizontal");
                Object switch_nextanswer = findPreference.invoke(thisObject, "switch_nextanswer");
                Object preference_clean = findPreference.invoke(thisObject, "preference_clean");
                Object switch_autoclean = findPreference.invoke(thisObject, "switch_autoclean");
                Object switch_feedtophot = findPreference.invoke(thisObject, "switch_feedtophot");
                Object switch_minehybrid = findPreference.invoke(thisObject, "switch_minehybrid");

                setOnPreferenceChangeListener.invoke(findPreference.invoke(thisObject, "accept_eula"), thisObject);
                setOnPreferenceClickListener.invoke(switch_externlink, thisObject);
                setOnPreferenceClickListener.invoke(switch_externlinkex, thisObject);
                setOnPreferenceClickListener.invoke(switch_tag, thisObject);
                setOnPreferenceClickListener.invoke(switch_thirdpartylogin, thisObject);
                setOnPreferenceClickListener.invoke(switch_autorefresh, thisObject);
                setOnPreferenceClickListener.invoke(switch_livebutton, thisObject);
                setOnPreferenceClickListener.invoke(switch_reddot, thisObject);
                setOnPreferenceClickListener.invoke(switch_vipbanner, thisObject);
                setOnPreferenceClickListener.invoke(switch_vipnav, thisObject);
                setOnPreferenceClickListener.invoke(switch_videonav, thisObject);
                setOnPreferenceClickListener.invoke(switch_friendnav, thisObject);
                setOnPreferenceClickListener.invoke(switch_panelnav, thisObject);
                setOnPreferenceClickListener.invoke(switch_findnav, thisObject);
                setOnPreferenceClickListener.invoke(switch_article, thisObject);
                setOnPreferenceClickListener.invoke(switch_navres, thisObject);
                setOnPreferenceClickListener.invoke(switch_nipple, thisObject);
                setOnPreferenceClickListener.invoke(switch_horizontal, thisObject);
                setOnPreferenceClickListener.invoke(switch_nextanswer, thisObject);
                setOnPreferenceClickListener.invoke(preference_clean, thisObject);
                setOnPreferenceClickListener.invoke(switch_autoclean, thisObject);
                setOnPreferenceClickListener.invoke(preference_version, thisObject);
                setOnPreferenceClickListener.invoke(preference_author, thisObject);
                setOnPreferenceClickListener.invoke(preference_help, thisObject);
                setOnPreferenceClickListener.invoke(preference_channel, thisObject);
                setOnPreferenceClickListener.invoke(preference_telegram, thisObject);
                setOnPreferenceClickListener.invoke(preference_sourcecode, thisObject);
                setOnPreferenceClickListener.invoke(preference_donate, thisObject);
                setOnPreferenceClickListener.invoke(switch_feedtophot, thisObject);
                setOnPreferenceClickListener.invoke(switch_minehybrid, thisObject);

                String loaded_version = Helper.modRes.getString(R.string.app_version);
                setSummary.invoke(preference_version, loaded_version);

                if (Helper.officialZhihu) {
                    String real_version = null;
                    try {
                        real_version = Helper.context.getPackageManager().getResourcesForApplication(modulePackage).getString(R.string.app_version);
                    } catch (Exception ignore) {
                    }
                    if (real_version == null || loaded_version.equals(real_version)) {
                        setVisible.invoke(preference_status, false);
                    } else {
                        setOnPreferenceClickListener.invoke(preference_status, thisObject);
                        Object category_eula = findPreference.invoke(thisObject, "category_eula");
                        Object category_ads = findPreference.invoke(thisObject, "category_ads");
                        Object category_misc = findPreference.invoke(thisObject, "category_misc");
                        Object category_ui = findPreference.invoke(thisObject, "category_ui");
                        Object category_nav = findPreference.invoke(thisObject, "category_nav");
                        Object category_swap_answers = findPreference.invoke(thisObject, "category_swap_answers");
                        Object category_filter = findPreference.invoke(thisObject, "category_filter");
                        Object category_webview = findPreference.invoke(thisObject, "category_webview");
                        Object category_cleaner = findPreference.invoke(thisObject, "category_cleaner");
                        Object category_debug = findPreference.invoke(thisObject, "category_debug");
                        setVisible.invoke(category_eula, false);
                        setVisible.invoke(category_ads, false);
                        setVisible.invoke(category_misc, false);
                        setVisible.invoke(category_ui, false);
                        setVisible.invoke(category_nav, false);
                        setVisible.invoke(category_swap_answers, false);
                        setVisible.invoke(category_filter, false);
                        setVisible.invoke(category_webview, false);
                        setVisible.invoke(category_cleaner, false);
                        setVisible.invoke(category_debug, false);
                        return null;
                    }
                } else {
                    setVisible.invoke(preference_status, false);
                }

                setIcon.invoke(preference_status, Helper.modRes.getDrawable(R.drawable.ic_refresh));
                setIcon.invoke(findPreference.invoke(thisObject, "switch_mainswitch"), Helper.modRes.getDrawable(R.drawable.ic_toggle_on));
                setIcon.invoke(findPreference.invoke(thisObject, "switch_launchad"), Helper.modRes.getDrawable(R.drawable.ic_ad_units));
                setIcon.invoke(findPreference.invoke(thisObject, "switch_feedad"), Helper.modRes.getDrawable(R.drawable.ic_table_rows));
                setIcon.invoke(findPreference.invoke(thisObject, "switch_answerlistad"), Helper.modRes.getDrawable(R.drawable.ic_format_list));
                setIcon.invoke(findPreference.invoke(thisObject, "switch_commentad"), Helper.modRes.getDrawable(R.drawable.ic_comment));
                setIcon.invoke(findPreference.invoke(thisObject, "switch_sharead"), Helper.modRes.getDrawable(R.drawable.ic_share));
                setIcon.invoke(findPreference.invoke(thisObject, "switch_answerad"), Helper.modRes.getDrawable(R.drawable.ic_notes));
                setIcon.invoke(findPreference.invoke(thisObject, "switch_searchad"), Helper.modRes.getDrawable(R.drawable.ic_search));
                setIcon.invoke(findPreference.invoke(thisObject, "switch_video"), Helper.modRes.getDrawable(R.drawable.ic_play_circle));
                setIcon.invoke(findPreference.invoke(thisObject, "switch_removearticle"), Helper.modRes.getDrawable(R.drawable.ic_article));
                setIcon.invoke(findPreference.invoke(thisObject, "switch_pin"), Helper.modRes.getDrawable(R.drawable.ic_emoji_objects));
                setIcon.invoke(findPreference.invoke(thisObject, "switch_marketcard"), Helper.modRes.getDrawable(R.drawable.ic_vip));
                setIcon.invoke(findPreference.invoke(thisObject, "switch_club"), Helper.modRes.getDrawable(R.drawable.ic_group));
                setIcon.invoke(findPreference.invoke(thisObject, "switch_goods"), Helper.modRes.getDrawable(R.drawable.ic_local_mall));
                setIcon.invoke(findPreference.invoke(thisObject, "switch_related"), Helper.modRes.getDrawable(R.drawable.ic_search_off));
                setIcon.invoke(findPreference.invoke(thisObject, "switch_searchwords"), Helper.modRes.getDrawable(R.drawable.ic_plagiarism));
                setIcon.invoke(switch_externlink, Helper.modRes.getDrawable(R.drawable.ic_link));
                setIcon.invoke(switch_externlinkex, Helper.modRes.getDrawable(R.drawable.ic_link));
                setIcon.invoke(findPreference.invoke(thisObject, "switch_colormode"), Helper.modRes.getDrawable(R.drawable.ic_color));
                setIcon.invoke(switch_tag, Helper.modRes.getDrawable(R.drawable.ic_label));
                setIcon.invoke(findPreference.invoke(thisObject, "switch_statusbar"), Helper.modRes.getDrawable(R.drawable.ic_fullscreen));
                setIcon.invoke(findPreference.invoke(thisObject, "switch_fullscreen"), Helper.modRes.getDrawable(R.drawable.ic_fullscreen_exit));
                setIcon.invoke(switch_thirdpartylogin, Helper.modRes.getDrawable(R.drawable.ic_login));
                setIcon.invoke(switch_autorefresh, Helper.modRes.getDrawable(R.drawable.ic_refresh));
                setIcon.invoke(switch_livebutton, Helper.modRes.getDrawable(R.drawable.ic_live_tv));
                setIcon.invoke(switch_reddot, Helper.modRes.getDrawable(R.drawable.ic_mark_chat_unread));
                setIcon.invoke(switch_vipbanner, Helper.modRes.getDrawable(R.drawable.ic_vip_banner));
                setIcon.invoke(switch_vipnav, Helper.modRes.getDrawable(R.drawable.ic_vip_nav));
                setIcon.invoke(switch_videonav, Helper.modRes.getDrawable(R.drawable.ic_play_circle));
                setIcon.invoke(switch_friendnav, Helper.modRes.getDrawable(R.drawable.ic_person_add_alt));
                setIcon.invoke(switch_panelnav, Helper.modRes.getDrawable(R.drawable.ic_add_circle));
                setIcon.invoke(switch_findnav, Helper.modRes.getDrawable(R.drawable.ic_cross_star));
                setIcon.invoke(findPreference.invoke(thisObject, "switch_hotbanner"), Helper.modRes.getDrawable(R.drawable.ic_whatshot));
                setIcon.invoke(switch_article, Helper.modRes.getDrawable(R.drawable.ic_article));
                setIcon.invoke(switch_navres, Helper.modRes.getDrawable(R.drawable.ic_event));
                setIcon.invoke(switch_nipple, Helper.modRes.getDrawable(R.drawable.ic_do_disturb_on));
                setIcon.invoke(switch_horizontal, Helper.modRes.getDrawable(R.drawable.ic_swap_horiz));
                setIcon.invoke(findPreference.invoke(thisObject, "seekbar_sensitivity"), Helper.modRes.getDrawable(R.drawable.ic_bolt));
                setIcon.invoke(switch_nextanswer, Helper.modRes.getDrawable(R.drawable.ic_circle_down));
                setIcon.invoke(findPreference.invoke(thisObject, "edit_title"), Helper.regex_title != null ? Helper.modRes.getDrawable(R.drawable.ic_check) : Helper.modRes.getDrawable(R.drawable.ic_close));
                setIcon.invoke(findPreference.invoke(thisObject, "edit_author"), Helper.regex_author != null ? Helper.modRes.getDrawable(R.drawable.ic_check) : Helper.modRes.getDrawable(R.drawable.ic_close));
                setIcon.invoke(findPreference.invoke(thisObject, "edit_content"), Helper.regex_content != null ? Helper.modRes.getDrawable(R.drawable.ic_check) : Helper.modRes.getDrawable(R.drawable.ic_close));
                setIcon.invoke(findPreference.invoke(thisObject, "switch_webview_debug"), Helper.modRes.getDrawable(R.drawable.ic_code));
                setIcon.invoke(findPreference.invoke(thisObject, "switch_watermark"), Helper.modRes.getDrawable(R.drawable.ic_layers));
                setIcon.invoke(findPreference.invoke(thisObject, "switch_subscribe"), Helper.modRes.getDrawable(R.drawable.ic_person_add_alt));
                setIcon.invoke(findPreference.invoke(thisObject, "edit_js"), Helper.modRes.getDrawable(R.drawable.ic_javascript));
                setIcon.invoke(preference_clean, Helper.modRes.getDrawable(R.drawable.ic_delete));
                setIcon.invoke(switch_autoclean, Helper.modRes.getDrawable(R.drawable.ic_auto_delete));
                setIcon.invoke(findPreference.invoke(thisObject, "switch_silenceclean"), Helper.modRes.getDrawable(R.drawable.ic_notifications_off));
                setIcon.invoke(findPreference.invoke(thisObject, "switch_hidetoast"), Helper.modRes.getDrawable(R.drawable.ic_tooltip));
                setIcon.invoke(preference_version, Helper.modRes.getDrawable(R.drawable.ic_info));
                setIcon.invoke(preference_author, Helper.modRes.getDrawable(R.drawable.ic_person));
                setIcon.invoke(preference_help, Helper.modRes.getDrawable(R.drawable.ic_help));
                setIcon.invoke(preference_channel, Helper.modRes.getDrawable(R.drawable.ic_rss_feed));
                setIcon.invoke(preference_telegram, Helper.modRes.getDrawable(R.drawable.ic_telegram));
                setIcon.invoke(preference_sourcecode, Helper.modRes.getDrawable(R.drawable.ic_github));
                setIcon.invoke(preference_donate, Helper.modRes.getDrawable(R.drawable.ic_monetization));
                setIcon.invoke(findPreference.invoke(thisObject, "switch_feedtophot"), Helper.modRes.getDrawable(R.drawable.ic_whatshot));
                setIcon.invoke(findPreference.invoke(thisObject, "switch_minehybrid"), Helper.modRes.getDrawable(R.drawable.ic_viewcard));

                if (Helper.prefs.getBoolean("accept_eula", false)) {
                    Object category_eula = findPreference.invoke(thisObject, "category_eula");
                    setVisible.invoke(category_eula, false);
                } else {
                    Object switch_main = findPreference.invoke(param.thisObject, "switch_mainswitch");
                    setChecked.invoke(switch_main, false);
                }

                setSummary.invoke(preference_clean, "广告缓存和日志文件 " + Cleaner.humanReadableByteCount(Cleaner.getFileSize(Cleaner.getCacheFiles())));

                return null;
            }
        });
        XposedHelpers.findAndHookMethod(DebugFragment, onPreferenceClick_MethodName, Preference, new XC_MethodReplacement() {
            @Override
            protected Object replaceHookedMethod(MethodHookParam param) throws Throwable {
                Object preference = param.args[0];
                switch ((String) getKey.invoke(preference)) {
                    case "preference_status":
                        System.exit(0);
                        break;
                    case "preference_version":
                        version_click++;
                        if (version_click == 5) {
                            Helper.toast("点我次数再多，更新也不会变快哦", Toast.LENGTH_SHORT);
                            version_click = 0;
                        }
                        break;
                    case "preference_author":
                        author_click++;
                        if (author_click == 5) {
                            Helper.toast(Helper.modRes.getStringArray(R.array.click_author)[new Random().nextInt(4)], Toast.LENGTH_SHORT);
                            author_click = 0;
                        }
                        break;
                    case "preference_help":
                        Uri uri_help = Uri.parse("https://github.com/shatyuka/Zhiliao/wiki");
                        Intent intent_help = new Intent(Intent.ACTION_VIEW, uri_help);
                        ((Context) getContext.invoke(param.thisObject)).startActivity(intent_help);
                        break;
                    case "preference_channel":
                        Uri uri_channel = Uri.parse("https://t.me/zhiliao");
                        Intent intent_channel = new Intent(Intent.ACTION_VIEW, uri_channel);
                        ((Context) getContext.invoke(param.thisObject)).startActivity(intent_channel);
                        break;
                    case "preference_telegram":
                        Uri uri_telegram = Uri.parse("https://t.me/joinchat/OibCWxbdCMkJ2fG8J1DpQQ");
                        Intent intent_telegram = new Intent(Intent.ACTION_VIEW, uri_telegram);
                        ((Context) getContext.invoke(param.thisObject)).startActivity(intent_telegram);
                        break;
                    case "preference_sourcecode":
                        Uri uri_sourcecode = Uri.parse("https://github.com/shatyuka/Zhiliao");
                        Intent intent_sourcecode = new Intent(Intent.ACTION_VIEW, uri_sourcecode);
                        ((Context) getContext.invoke(param.thisObject)).startActivity(intent_sourcecode);
                        break;
                    case "preference_donate":
                        Uri uri_donate = Uri.parse("https://github.com/shatyuka/Zhiliao/wiki/Donate");
                        Intent intent_donate = new Intent(Intent.ACTION_VIEW, uri_donate);
                        ((Context) getContext.invoke(param.thisObject)).startActivity(intent_donate);
                        break;
                    case "switch_externlink":
                        Object switch_externlinkex = findPreference.invoke(param.thisObject, "switch_externlinkex");
                        setChecked.invoke(switch_externlinkex, false);
                        break;
                    case "switch_externlinkex":
                        Object switch_externlink = findPreference.invoke(param.thisObject, "switch_externlink");
                        setChecked.invoke(switch_externlink, false);
                        break;
                    case "preference_clean":
                        String size = Cleaner.humanReadableByteCount(Cleaner.doClean());
                        if (!Helper.prefs.getBoolean("switch_silenceclean", false)) {
                            Toast.makeText(Helper.context, "共清理 " + size + " 临时文件", Toast.LENGTH_SHORT).show();
                        }
                        setSummary.invoke(preference, "广告缓存和日志文件 " + Cleaner.humanReadableByteCount(Cleaner.getFileSize(Cleaner.getCacheFiles())));
                        break;
                    case "switch_navres":
                        Helper.deleteDirectory(Helper.context.getFilesDir() + "/bottom_nav");
                    case "switch_tag":
                    case "switch_thirdpartylogin":
                    case "switch_autorefresh":
                    case "switch_livebutton":
                    case "switch_reddot":
                    case "switch_vipbanner":
                    case "switch_vipnav":
                    case "switch_videonav":
                    case "switch_friendnav":
                    case "switch_panelnav":
                    case "switch_findnav":
                    case "switch_article":
                    case "switch_horizontal":
                    case "switch_nextanswer":
                    case "switch_nipple":
                    case "switch_autoclean":
                    case "switch_feedtophot":
                    case "switch_minehybrid":
                        Helper.toast("重启知乎生效", Toast.LENGTH_SHORT);
                        break;
                }
                return false;
            }
        });
        XposedBridge.hookMethod(debugOnPreferenceChangeMethod, new XC_MethodReplacement() {
            @Override
            protected Object replaceHookedMethod(MethodHookParam param) throws Throwable {
                if ((boolean) param.args[1]) {
                    Object switch_main = findPreference.invoke(param.thisObject, "switch_mainswitch");
                    setChecked.invoke(switch_main, true);
                    Object category_eula = findPreference.invoke(param.thisObject, "category_eula");
                    setVisible.invoke(category_eula, false);
                }
                return true;
            }
        });
        XposedBridge.hookMethod(editTextSetTextMethod, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) throws Throwable {
                Object thisObject = param.thisObject;
                switch ((String) getKey.invoke(thisObject)) {
                    case "edit_title":
                        Helper.regex_title = Helper.compileRegex((String) getText.invoke(thisObject));
                        setIcon.invoke(thisObject, Helper.regex_title != null ? Helper.modRes.getDrawable(R.drawable.ic_check) : Helper.modRes.getDrawable(R.drawable.ic_close));
                        break;
                    case "edit_author":
                        Helper.regex_author = Helper.compileRegex((String) getText.invoke(thisObject));
                        setIcon.invoke(thisObject, Helper.regex_author != null ? Helper.modRes.getDrawable(R.drawable.ic_check) : Helper.modRes.getDrawable(R.drawable.ic_close));
                        break;
                    case "edit_content":
                        Helper.regex_content = Helper.compileRegex((String) getText.invoke(thisObject));
                        setIcon.invoke(thisObject, Helper.regex_content != null ? Helper.modRes.getDrawable(R.drawable.ic_check) : Helper.modRes.getDrawable(R.drawable.ic_close));
                        break;
                }
            }
        });
        XposedHelpers.findAndHookConstructor(SeekBarPreference, Context.class, AttributeSet.class, int.class, int.class, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) throws Throwable {
                SeekBarPreference_mMin.setInt(param.thisObject, 1);
            }
        });
        XposedBridge.hookMethod(seekBarProgressMethod, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) throws Throwable {
                Object thisObject = param.thisObject;
                if ("seekbar_sensitivity".equals(getKey.invoke(thisObject))) {
                    Helper.sensitivity = 10 - (int) param.args[0];
                }
            }
        });
        XposedHelpers.findAndHookMethod(OnSeekBarChangeListener, "onProgressChanged", SeekBar.class, int.class, boolean.class, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) throws Throwable {
                Object thisObject = OnSeekBarChangeListener_seekBarPreferenceInstance.get(param.thisObject);
                TextView textView = (TextView) SeekBarPreference_mSeekBarValueTextView.get(thisObject);
                textView.setText(String.valueOf(SeekBarPreference_mMin.getInt(thisObject) + (int) param.args[1]));
            }
        });

        XposedHelpers.findAndHookMethod(Dialog.class, "dismiss", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                Dialog dialog = (Dialog) param.thisObject;
                if (dialog.isShowing()) {
                    View view = dialog.getWindow().getCurrentFocus();
                    if (view != null) {
                        InputMethodManager imm = (InputMethodManager) Helper.context.getSystemService(Activity.INPUT_METHOD_SERVICE);
                        imm.hideSoftInputFromWindow(view.getRootView().getWindowToken(), 0);
                    }
                }
            }
        });

        XposedHelpers.findAndHookMethod(SettingsFragment, "onViewCreated", View.class, Bundle.class, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                Helper.settingsView = param.args[0];
            }
        });

        XposedHelpers.findAndHookMethod(BasePreferenceFragment, "onDestroyView", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (param.thisObject.getClass() == SettingsFragment) {
                    Helper.settingsView = null;
                }
            }
        });
    }
}
