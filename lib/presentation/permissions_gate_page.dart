import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:permission_handler/permission_handler.dart';
import 'package:shared_preferences/shared_preferences.dart';

import '../data/native_bridge.dart';
import 'app_shell.dart';
import 'ui.dart';

class PermissionsGatePage extends StatefulWidget {
  const PermissionsGatePage({super.key});

  @override
  State<PermissionsGatePage> createState() => _PermissionsGatePageState();
}

class _PermissionsGatePageState extends State<PermissionsGatePage>
    with WidgetsBindingObserver {
  final _bridge = NativeBridge();

  bool _loading = true;
  bool _write = false;
  bool _exact = false;
  bool _notif = false;
  bool _batteryOk = true;
  bool _hibernationChecked = false;

  bool get _allGranted =>
      _write && _exact && _notif && _batteryOk && _hibernationChecked;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _refreshPermissions();
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    super.dispose();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.resumed) {
      _refreshPermissions();
    }
  }

  Future<void> _refreshPermissions() async {
    final write = await _bridge.canWriteSettings();
    final exact = await _bridge.canScheduleExact();
    final notif = await Permission.notification.isGranted;
    final batteryOk = await _bridge.isIgnoringBatteryOptimizations();
    final prefs = await SharedPreferences.getInstance();
    final hibChecked = prefs.getBool('hibernation_checked') ?? false;

    if (!mounted) return;
    setState(() {
      _write = write;
      _exact = exact;
      _notif = notif;
      _batteryOk = batteryOk;
      _hibernationChecked = hibChecked;
      _loading = false;
    });
  }

  Future<void> _markHibernationChecked() async {
    await _bridge.openHibernationSettings();
    final prefs = await SharedPreferences.getInstance();
    await prefs.setBool('hibernation_checked', true);
    if (!mounted) return;
    setState(() => _hibernationChecked = true);
  }

  Future<void> _requestNotif() async {
    final status = await Permission.notification.request();
    if (status.isPermanentlyDenied) {
      await openAppSettings();
    }
    await _refreshPermissions();
  }

  Future<void> _continueToApp() async {
    if (!_allGranted) {
      HapticFeedback.heavyImpact();
      showToast(
        context,
        'Veuillez activer toutes les autorisations requises pour continuer.',
      );
      return;
    }

    final prefs = await SharedPreferences.getInstance();
    await prefs.setBool('permissions_ready', true);
    HapticFeedback.mediumImpact();

    if (!mounted) return;
    Navigator.of(context).pushReplacement(
      MaterialPageRoute(builder: (_) => const AppShell()),
    );
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: AppC.bg,
      body: SafeArea(
        child: Padding(
          padding: const EdgeInsets.fromLTRB(20, 16, 20, 24),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                'Étape finale obligatoire',
                style: tx(13, w: FontWeight.w700, c: AppC.indigo),
              ),
              const SizedBox(height: 4),
              Text(
                'Autorisations requises',
                style: tx(26, w: FontWeight.w800, ls: -0.5),
              ),
              const SizedBox(height: 6),
              Text(
                'Activez chaque autorisation ci-dessous pour que Healthy Screen change le fond d\'écran, la luminosité et envoie les rappels à l\'heure.',
                style: tx(13, c: AppC.muted, h: 1.4),
              ),
              const SizedBox(height: 18),
              Expanded(
                child: _loading
                    ? const Center(
                        child: CircularProgressIndicator(color: AppC.indigo),
                      )
                    : ListView(
                        children: [
                          _PermTile(
                            title: 'Modifier la luminosité',
                            subtitle:
                                'Adapte l\'écran matin, après-midi, crépuscule et nuit',
                            granted: _write,
                            onAction: () => _bridge.openWriteSettings(),
                          ),
                          const SizedBox(height: 10),
                          _PermTile(
                            title: 'Alarmes exactes',
                            subtitle:
                                'Déclenche chaque phase circadienne à l\'heure prévue',
                            granted: _exact,
                            onAction: () => _bridge.openExactAlarmSettings(),
                          ),
                          const SizedBox(height: 10),
                          _PermTile(
                            title: 'Notifications',
                            subtitle:
                                'Affiche les messages d\'accompagnement à chaque phase',
                            granted: _notif,
                            onAction: _requestNotif,
                          ),
                          const SizedBox(height: 10),
                          _PermTile(
                            title: 'Batterie sans restriction',
                            subtitle:
                                'Empêche Android de bloquer les changements automatiques',
                            granted: _batteryOk,
                            onAction: () =>
                                _bridge.openBatteryOptimizationSettings(),
                          ),
                          const SizedBox(height: 10),
                          _PermTile(
                            title: 'Suspendre activité appli si inutilisée',
                            subtitle:
                                'Ouvrez les paramètres et désactivez cette option pour garder les transitions actives',
                            granted: _hibernationChecked,
                            onAction: _markHibernationChecked,
                          ),
                        ],
                      ),
              ),
              const SizedBox(height: 14),
              SizedBox(
                width: double.infinity,
                child: FilledButton(
                  style: FilledButton.styleFrom(
                    backgroundColor: _allGranted ? AppC.indigo : AppC.muted,
                    foregroundColor: Colors.white,
                    padding: const EdgeInsets.symmetric(vertical: 15),
                    shape: RoundedRectangleBorder(
                      borderRadius: BorderRadius.circular(18),
                    ),
                  ),
                  onPressed: _continueToApp,
                  child: Text(
                    _allGranted
                        ? 'Accéder à l\'application'
                        : 'Activez toutes les autorisations pour continuer',
                    textAlign: TextAlign.center,
                    style: tx(14, w: FontWeight.w700, c: Colors.white),
                  ),
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _PermTile extends StatelessWidget {
  const _PermTile({
    required this.title,
    required this.subtitle,
    required this.granted,
    required this.onAction,
  });

  final String title;
  final String subtitle;
  final bool granted;
  final VoidCallback onAction;

  @override
  Widget build(BuildContext context) {
    return AppCard(
      padding: const EdgeInsets.all(14),
      child: Row(
        children: [
          Icon(
            granted ? Icons.check_circle_rounded : Icons.error_outline_rounded,
            color: granted ? AppC.teal : AppC.dusk,
            size: 24,
          ),
          const SizedBox(width: 12),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(title, style: tx(14, w: FontWeight.w700)),
                const SizedBox(height: 2),
                Text(subtitle, style: tx(12, c: AppC.muted, h: 1.3)),
              ],
            ),
          ),
          const SizedBox(width: 8),
          if (granted)
            Container(
              padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
              decoration: BoxDecoration(
                color: withA(AppC.teal, 0.14),
                borderRadius: BorderRadius.circular(12),
              ),
              child: Text(
                'Actif',
                style: tx(11, w: FontWeight.w700, c: AppC.teal),
              ),
            )
          else
            FilledButton.tonal(
              style: FilledButton.styleFrom(
                visualDensity: VisualDensity.compact,
                backgroundColor: AppC.cardTint,
                foregroundColor: AppC.indigo,
              ),
              onPressed: onAction,
              child: const Text('Activer'),
            ),
        ],
      ),
    );
  }
}
