import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'permissions_gate_page.dart';

import 'app_shell.dart';
import 'ui.dart';

class _GuideStep {
  const _GuideStep({
    required this.icon,
    required this.color,
    required this.badge,
    required this.title,
    required this.description,
    required this.tip,
  });

  final IconData icon;
  final Color color;
  final String badge;
  final String title;
  final String description;
  final String tip;
}

const _guideSteps = [
  _GuideStep(
    icon: Icons.wb_twilight_rounded,
    color: AppC.indigo,
    badge: '1 / 4 · Rythme',
    title: 'Quatre phases pour votre journée',
    description:
        'Healthy Screen adapte l\'ambiance de votre écran selon l\'heure : Matin, Après-midi, Crépuscule et Nuit.',
    tip: 'Vous pouvez personnaliser chaque horaire directement depuis l\'Accueil.',
  ),
  _GuideStep(
    icon: Icons.tune_rounded,
    color: AppC.sky,
    badge: '2 / 4 · Réglages',
    title: 'Laisser l\'app agir en arrière-plan',
    description:
        'Les autorisations (luminosité, alarmes exactes, notifications et batterie) permettent aux changements de se faire à l\'heure prévue.',
    tip: 'Activez-les depuis la carte « Configuration requise » sur l\'Accueil.',
  ),
  _GuideStep(
    icon: Icons.auto_awesome_mosaic_rounded,
    color: AppC.teal,
    badge: '3 / 4 · Fonds & Pause',
    title: 'Des fonds qui suivent la lumière',
    description:
        'Choisissez un thème complet dans l\'onglet Fonds, enregistrez votre fond habituel et mettez en pause dès que vous le souhaitez.',
    tip: 'La pause restaure votre fond habituel sans casser la planification.',
  ),
  _GuideStep(
    icon: Icons.self_improvement_rounded,
    color: AppC.night,
    badge: '4 / 4 · Mon espace',
    title: 'Suivre votre temps et rester concentré',
    description:
        'Consultez votre temps d\'écran, fixez des limites douces et lancez des sessions Pomodoro, Deep work ou Détox express.',
    tip: 'Touchez la jauge circulaire pour inspecter chaque application.',
  ),
];

class OnboardingPage extends StatefulWidget {
  const OnboardingPage({super.key});

  @override
  State<OnboardingPage> createState() => _OnboardingPageState();
}

class _OnboardingPageState extends State<OnboardingPage> {
  final PageController _pageController = PageController();
  int _index = 0;

  @override
  void dispose() {
    _pageController.dispose();
    super.dispose();
  }

 Future<void> _finish() async {
    final prefs = await SharedPreferences.getInstance();
    await prefs.setBool('onboarding_done', true);
    HapticFeedback.mediumImpact();
    if (!mounted) return;
    Navigator.of(context).pushReplacement(
      MaterialPageRoute(builder: (_) => const PermissionsGatePage()),
    );
  }

  void _next() {
    if (_index < _guideSteps.length - 1) {
      _pageController.nextPage(
        duration: const Duration(milliseconds: 280),
        curve: Curves.easeOutCubic,
      );
    } else {
      _finish();
    }
  }

  @override
  Widget build(BuildContext context) {
    final isLast = _index == _guideSteps.length - 1;

    return Scaffold(
      backgroundColor: AppC.bg,
      body: SafeArea(
        child: Padding(
          padding: const EdgeInsets.fromLTRB(20, 14, 20, 24),
          child: Column(
            children: [
              Row(
                children: [
                  Text(
                    'Guide de démarrage',
                    style: tx(14, w: FontWeight.w700, c: AppC.indigo),
                  ),
                  const Spacer(),
                  if (!isLast)
                    TextButton(
                      onPressed: _finish,
                      child: Text(
                        'Passer',
                        style: tx(13, w: FontWeight.w600, c: AppC.muted),
                      ),
                    ),
                ],
              ),
              const SizedBox(height: 12),
              Expanded(
                child: PageView.builder(
                  controller: _pageController,
                  itemCount: _guideSteps.length,
                  onPageChanged: (i) => setState(() => _index = i),
                  itemBuilder: (_, i) {
                    final step = _guideSteps[i];
                    return Column(
                      mainAxisAlignment: MainAxisAlignment.center,
                      children: [
                        Container(
                          width: 92,
                          height: 92,
                          decoration: BoxDecoration(
                            color: withA(step.color, 0.14),
                            shape: BoxShape.circle,
                          ),
                          child: Icon(step.icon, size: 44, color: step.color),
                        ),
                        const SizedBox(height: 20),
                        Container(
                          padding: const EdgeInsets.symmetric(
                            horizontal: 12,
                            vertical: 5,
                          ),
                          decoration: BoxDecoration(
                            color: AppC.cardTint,
                            borderRadius: BorderRadius.circular(20),
                          ),
                          child: Text(
                            step.badge,
                            style: tx(11, w: FontWeight.w700, c: step.color),
                          ),
                        ),
                        const SizedBox(height: 14),
                        Text(
                          step.title,
                          textAlign: TextAlign.center,
                          style: tx(24, w: FontWeight.w800, ls: -0.4),
                        ),
                        const SizedBox(height: 12),
                        Text(
                          step.description,
                          textAlign: TextAlign.center,
                          style: tx(14, c: AppC.muted, h: 1.45),
                        ),
                        const SizedBox(height: 20),
                        AppCard(
                          padding: const EdgeInsets.all(14),
                          color: AppC.cardTint,
                          child: Row(
                            children: [
                              Icon(
                                Icons.lightbulb_outline_rounded,
                                color: step.color,
                                size: 20,
                              ),
                              const SizedBox(width: 10),
                              Expanded(
                                child: Text(
                                  step.tip,
                                  style: tx(12, w: FontWeight.w500, c: AppC.ink, h: 1.35),
                                ),
                              ),
                            ],
                          ),
                        ),
                      ],
                    );
                  },
                ),
              ),
              const SizedBox(height: 16),
              Row(
                mainAxisAlignment: MainAxisAlignment.center,
                children: List.generate(_guideSteps.length, (i) {
                  final active = i == _index;
                  return AnimatedContainer(
                    duration: const Duration(milliseconds: 220),
                    margin: const EdgeInsets.symmetric(horizontal: 4),
                    width: active ? 22 : 8,
                    height: 8,
                    decoration: BoxDecoration(
                      color: active ? AppC.indigo : AppC.stroke,
                      borderRadius: BorderRadius.circular(4),
                    ),
                  );
                }),
              ),
              const SizedBox(height: 20),
              SizedBox(
                width: double.infinity,
                child: FilledButton(
                  style: FilledButton.styleFrom(
                    backgroundColor: AppC.indigo,
                    foregroundColor: Colors.white,
                    padding: const EdgeInsets.symmetric(vertical: 15),
                    shape: RoundedRectangleBorder(
                      borderRadius: BorderRadius.circular(18),
                    ),
                  ),
                  onPressed: _next,
                  child: Text(
                    isLast ? 'Commencer' : 'Suivant',
                    style: tx(15, w: FontWeight.w700, c: Colors.white),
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