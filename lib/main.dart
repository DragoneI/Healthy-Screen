import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import 'presentation/app_locale.dart';
import 'presentation/splash_video_page.dart';
import 'presentation/ui.dart';

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  await AppLocaleController.instance.init();

SystemChrome.setEnabledSystemUIMode(SystemUiMode.edgeToEdge);
SystemChrome.setSystemUIOverlayStyle(
  const SystemUiOverlayStyle(
    statusBarColor: Colors.transparent,
    statusBarIconBrightness: Brightness.dark,
    systemNavigationBarColor: Colors.transparent,   // white → transparent
    systemNavigationBarDividerColor: Colors.transparent,
    systemNavigationBarIconBrightness: Brightness.dark,
    systemNavigationBarContrastEnforced: false,
  ),
);
  runApp(const HealthyScreenApp());
}

class HealthyScreenApp extends StatelessWidget {
  const HealthyScreenApp({super.key});

  @override
  Widget build(BuildContext context) {
    return AnimatedBuilder(
      animation: AppLocaleController.instance,
      builder: (context, _) {
        final ctrl = AppLocaleController.instance;
        return MaterialApp(
          title: 'Healthy Screen',
          debugShowCheckedModeBanner: false,
          locale: ctrl.locale,
          theme: ThemeData(
            useMaterial3: true,
            scaffoldBackgroundColor: AppC.bg,
            colorScheme: ColorScheme.fromSeed(
              seedColor: AppC.indigo,
              brightness: Brightness.light,
              surface: AppC.card,
            ),
          ),
          builder: (context, child) => Directionality(
            textDirection: ctrl.isRtl ? TextDirection.rtl : TextDirection.ltr,
            child: child!,
          ),
          home: const SplashVideoPage(),
        );
      },
    );
  }
}