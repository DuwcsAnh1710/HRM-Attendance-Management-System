import 'package:flutter/material.dart';

import '../../core/theme/app_theme.dart';

enum AppTone { neutral, info, success, warning, error }

class AppStatusBadge extends StatelessWidget {
  const AppStatusBadge({
    super.key,
    required this.label,
    this.tone = AppTone.neutral,
  });

  factory AppStatusBadge.fromStatus(String status) {
    return switch (status.toUpperCase()) {
      'COMPLETED' || 'APPROVED' || 'ACTIVE' || 'RECORDED' || 'PASSED' =>
        AppStatusBadge(label: _translate(status), tone: AppTone.success),
      'OPEN' || 'IN_PROGRESS' =>
        AppStatusBadge(label: _translate(status), tone: AppTone.info),
      'PENDING' || 'REVIEW_REQUIRED' || 'ON_LEAVE' =>
        AppStatusBadge(label: _translate(status), tone: AppTone.warning),
      'ABSENT' || 'REJECTED' || 'REVOKED' || 'WITHDRAWN' || 'FAILED' || 'INACTIVE' =>
        AppStatusBadge(label: _translate(status), tone: AppTone.error),
      _ => AppStatusBadge(label: _translate(status), tone: AppTone.neutral),
    };
  }

  static String _translate(String status) => switch (status.toUpperCase()) {
    'COMPLETED' => 'Hoàn tất',
    'OPEN' => 'Đang trong ca',
    'REVIEW_REQUIRED' => 'Cần xem xét',
    'ABSENT' => 'Vắng mặt',
    'APPROVED' => 'Đã duyệt',
    'PENDING' => 'Chờ duyệt',
    'REJECTED' => 'Từ chối',
    'CANCELLED' => 'Đã hủy',
    'ACTIVE' => 'Đang hoạt động',
    'RECORDED' => 'Đã đồng ý',
    'WITHDRAWN' => 'Đã thu hồi',
    'REVOKED' => 'Đã thu hồi',
    'NONE' => 'Chưa thiết lập',
    _ => status,
  };

  final String label;
  final AppTone tone;

  @override
  Widget build(BuildContext context) {
    final (bg, fg) = switch (tone) {
      AppTone.neutral => (const Color(0xFFF1F5F9), AppColors.muted),
      AppTone.info => (AppColors.primarySoft, AppColors.primaryDark),
      AppTone.success => (AppColors.successSoft, AppColors.success),
      AppTone.warning => (AppColors.warningSoft, AppColors.warning),
      AppTone.error => (AppColors.errorSoft, AppColors.error),
    };

    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
      decoration: BoxDecoration(
        color: bg,
        borderRadius: BorderRadius.circular(20),
      ),
      child: Text(
        label,
        style: TextStyle(
          color: fg,
          fontSize: 12,
          fontWeight: FontWeight.w600,
        ),
      ),
    );
  }
}

class AppInfoBanner extends StatelessWidget {
  const AppInfoBanner({
    super.key,
    required this.message,
    this.tone = AppTone.info,
    this.icon,
    this.action,
  });

  final String message;
  final AppTone tone;
  final IconData? icon;
  final Widget? action;

  @override
  Widget build(BuildContext context) {
    final (bg, fg, defaultIcon) = switch (tone) {
      AppTone.neutral => (const Color(0xFFF1F5F9), AppColors.ink, Icons.info_outline),
      AppTone.info => (AppColors.primarySoft, AppColors.primaryDark, Icons.info_outline),
      AppTone.success => (AppColors.successSoft, AppColors.success, Icons.check_circle_outline),
      AppTone.warning => (AppColors.warningSoft, AppColors.warning, Icons.warning_amber_rounded),
      AppTone.error => (AppColors.errorSoft, AppColors.error, Icons.error_outline),
    };

    return Container(
      width: double.infinity,
      padding: const EdgeInsets.all(14),
      decoration: BoxDecoration(
        color: bg,
        borderRadius: BorderRadius.circular(14),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Icon(icon ?? defaultIcon, color: fg, size: 20),
              const SizedBox(width: 10),
              Expanded(
                child: Text(
                  message,
                  style: TextStyle(color: fg, fontSize: 13.5, height: 1.4),
                ),
              ),
            ],
          ),
          if (action != null) ...[
            const SizedBox(height: 8),
            action!,
          ],
        ],
      ),
    );
  }
}

class AppSectionHeader extends StatelessWidget {
  const AppSectionHeader({
    super.key,
    required this.title,
    this.trailing,
  });

  final String title;
  final Widget? trailing;

  @override
  Widget build(BuildContext context) {
    return Row(
      children: [
        Expanded(
          child: Text(
            title,
            style: const TextStyle(
              fontSize: 16,
              fontWeight: FontWeight.w700,
              color: AppColors.ink,
            ),
          ),
        ),
        if (trailing != null) trailing!,
      ],
    );
  }
}

class AppEmptyState extends StatelessWidget {
  const AppEmptyState({
    super.key,
    required this.icon,
    required this.title,
    this.subtitle,
  });

  final IconData icon;
  final String title;
  final String? subtitle;

  @override
  Widget build(BuildContext context) {
    return Card(
      child: Padding(
        padding: const EdgeInsets.symmetric(horizontal: 20, vertical: 28),
        child: Column(
          children: [
            Icon(icon, size: 40, color: AppColors.muted),
            const SizedBox(height: 10),
            Text(
              title,
              textAlign: TextAlign.center,
              style: const TextStyle(
                fontWeight: FontWeight.w600,
                color: AppColors.ink,
              ),
            ),
            if (subtitle != null) ...[
              const SizedBox(height: 4),
              Text(
                subtitle!,
                textAlign: TextAlign.center,
                style: const TextStyle(fontSize: 13, color: AppColors.muted),
              ),
            ],
          ],
        ),
      ),
    );
  }
}
