import 'dart:math' as math;

import 'package:flutter/material.dart';

enum MrzScanPhase {
  waiting(Colors.white),
  reading(Colors.amber),
  valid(Colors.lightGreenAccent);

  const MrzScanPhase(this.color);

  final Color color;
}

class MrzCameraGuide {
  MrzCameraGuide(this.viewport) {
    const cardRatio = 1.586;
    final width = math.min(
      viewport.width * .88,
      viewport.height * .68 * cardRatio,
    );
    card = Rect.fromCenter(
      center: viewport.center(Offset.zero),
      width: width,
      height: width / cardRatio,
    );
    target = Rect.fromLTRB(
      card.left + 8,
      card.bottom - card.height / 3,
      card.right - 8,
      card.bottom - 5,
    );
  }

  final Size viewport;
  late final Rect card;
  late final Rect target;

  Rect visibleImageRect(Size imageSize) {
    final visible = applyBoxFit(BoxFit.cover, imageSize, viewport).source;
    return Alignment.center.inscribe(visible, Offset.zero & imageSize);
  }

  Rect targetInImage(Size imageSize) {
    final visible = visibleImageRect(imageSize);
    return Rect.fromLTRB(
      visible.left + target.left / viewport.width * visible.width,
      visible.top + target.top / viewport.height * visible.height,
      visible.left + target.right / viewport.width * visible.width,
      visible.top + target.bottom / viewport.height * visible.height,
    );
  }
}

class MrzCameraGuidePainter extends CustomPainter {
  const MrzCameraGuidePainter(this.guide, this.phase);

  final MrzCameraGuide guide;
  final MrzScanPhase phase;

  @override
  void paint(Canvas canvas, Size size) {
    final card = guide.card;
    if (card.isEmpty || guide.target.isEmpty) return;
    const radius = 12.0;
    final cutout = Path()
      ..fillType = PathFillType.evenOdd
      ..addRect(Offset.zero & size)
      ..addRRect(RRect.fromRectXY(card, radius, radius));
    canvas.drawPath(cutout, Paint()..color = const Color(0xA6000000));

    final target = RRect.fromRectXY(guide.target, 4, 4);
    canvas.drawRRect(
      target,
      Paint()
        ..color = phase.color
        ..style = PaintingStyle.stroke
        ..strokeWidth = 1.5,
    );

    final length = math.min(26.0, card.height / 4);
    final curve = math.min(radius, length);
    final brackets = Path();
    for (final (corner, dx, dy) in [
      (card.topLeft, 1, 1),
      (card.topRight, -1, 1),
      (card.bottomLeft, 1, -1),
      (card.bottomRight, -1, -1),
    ]) {
      brackets
        ..moveTo(corner.dx, corner.dy + dy * length)
        ..lineTo(corner.dx, corner.dy + dy * curve)
        ..quadraticBezierTo(
          corner.dx,
          corner.dy,
          corner.dx + dx * curve,
          corner.dy,
        )
        ..lineTo(corner.dx + dx * length, corner.dy);
    }
    canvas.drawPath(
      brackets,
      Paint()
        ..color = phase.color
        ..style = PaintingStyle.stroke
        ..strokeWidth = 4
        ..strokeCap = StrokeCap.round,
    );
  }

  @override
  bool shouldRepaint(MrzCameraGuidePainter oldDelegate) =>
      oldDelegate.guide.viewport != guide.viewport ||
      oldDelegate.phase != phase;
}
