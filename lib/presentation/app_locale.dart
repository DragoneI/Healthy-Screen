import 'package:flutter/material.dart';
import 'package:shared_preferences/shared_preferences.dart';

class AppLocaleController extends ChangeNotifier {
  AppLocaleController._();
  static final AppLocaleController instance = AppLocaleController._();

  static const _prefKey = 'app_locale';
  Locale _locale = const Locale('fr');

  Locale get locale => _locale;
  String get code => _locale.languageCode;

  Future<void> init() async {
    final prefs = await SharedPreferences.getInstance();
    final saved = prefs.getString(_prefKey);
    if (saved != null && saved.isNotEmpty) {
      _locale = Locale(saved);
    } else {
      final sysCode = WidgetsBinding.instance.platformDispatcher.locale.languageCode.toLowerCase();
      if (const {'fr', 'en', 'es', 'ar'}.contains(sysCode)) {
        _locale = Locale(sysCode);
      } else {
        _locale = const Locale('fr');
      }
    }
    notifyListeners();
  }

  Future<void> setLanguage(String langCode) async {
    final normalized = const {'fr', 'en', 'es', 'ar'}.contains(langCode) ? langCode : 'fr';
    _locale = Locale(normalized);
    final prefs = await SharedPreferences.getInstance();
    await prefs.setString(_prefKey, normalized);
    notifyListeners();
  }
}

class AppStrings {
  static const Map<String, Map<String, String>> _dict = {
    'fr': {
      'nav_home': 'Accueil',
      'nav_space': 'Mon espace',
      'nav_wallpapers': 'Fonds',
      'replay_tutorial': 'Revoir le tutoriel',
      'tutorial_reset_toast': 'Tutoriel réinitialisé pour le prochain lancement',
      'language': 'Langue',
      'choose_language': 'Choisir la langue',
      'wellness': 'Votre bien-être',
      'my_space': 'Mon espace',
      'screen_time': 'Temps d\'écran',
      'anti_procrastination': 'Modes anti-procrastination',
      'tip_of_moment': 'Conseil du moment',
      'all_tips': 'Tous les conseils',
      'test_mood': 'Tester une ambiance',
      'please_wait': 'Veuillez patienter, application de l\'ambiance en cours…',
      'morning': 'Matin',
      'afternoon': 'Après-midi',
      'dusk': 'Crépuscule',
      'night': 'Nuit',
      'pause': 'Mettre en pause',
      'resume': 'Reprendre l\'automatisation',
    },
    'en': {
      'nav_home': 'Home',
      'nav_space': 'My Space',
      'nav_wallpapers': 'Wallpapers',
      'replay_tutorial': 'Replay tutorial',
      'tutorial_reset_toast': 'Tutorial reset for next launch',
      'language': 'Language',
      'choose_language': 'Choose language',
      'wellness': 'Your well-being',
      'my_space': 'My Space',
      'screen_time': 'Screen time',
      'anti_procrastination': 'Focus & anti-procrastination',
      'tip_of_moment': 'Tip of the moment',
      'all_tips': 'All tips',
      'test_mood': 'Test an ambiance',
      'please_wait': 'Please wait, applying wallpaper ambiance…',
      'morning': 'Morning',
      'afternoon': 'Afternoon',
      'dusk': 'Dusk',
      'night': 'Night',
      'pause': 'Pause automation',
      'resume': 'Resume automation',
    },
    'es': {
      'nav_home': 'Inicio',
      'nav_space': 'Mi espacio',
      'nav_wallpapers': 'Fondos',
      'replay_tutorial': 'Ver tutorial de nuevo',
      'tutorial_reset_toast': 'Tutorial reiniciado para el próximo inicio',
      'language': 'Idioma',
      'choose_language': 'Elegir idioma',
      'wellness': 'Tu bienestar',
      'my_space': 'Mi espacio',
      'screen_time': 'Tiempo de pantalla',
      'anti_procrastination': 'Modos anti-procrastinación',
      'tip_of_moment': 'Consejo del momento',
      'all_tips': 'Todos los consejos',
      'test_mood': 'Probar un ambiente',
      'please_wait': 'Espera un momento, aplicando el ambiente…',
      'morning': 'Mañana',
      'afternoon': 'Tarde',
      'dusk': 'Atardecer',
      'night': 'Noche',
      'pause': 'Pausar automatización',
      'resume': 'Reanudar automatización',
    },
    'ar': {
      'nav_home': 'الرئيسية',
      'nav_space': 'مساحتي',
      'nav_wallpapers': 'الخلفيات',
      'replay_tutorial': 'إعادة الشرح التفاعلي',
      'tutorial_reset_toast': 'تمت إعادة ضبط الشرح للتشغيل القادم',
      'language': 'اللغة',
      'choose_language': 'اختر اللغة',
      'wellness': 'رفاهيتك الرقمية',
      'my_space': 'مساحتي',
      'screen_time': 'وقت الشاشة',
      'anti_procrastination': 'أوضاع التركيز',
      'tip_of_moment': 'نصيحة اللحظة',
      'all_tips': 'جميع النصائح',
      'test_mood': 'تجربة أجواء',
      'please_wait': 'يرجى الانتظار، جارٍ تطبيق الخلفية…',
      'morning': 'الصباح',
      'afternoon': 'بعد الظهر',
      'dusk': 'الغسق',
      'night': 'الليل',
      'pause': 'إيقاف مؤقت',
      'resume': 'استئناف التشغيل',
    },
  };

  static String t(String key) {
    final code = AppLocaleController.instance.code;
    return _dict[code]?[key] ?? _dict['fr']![key] ?? key;
  }
}