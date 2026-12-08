import 'dart:async';
import 'dart:io';

import 'package:camera/camera.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:google_mlkit_text_recognition/google_mlkit_text_recognition.dart';

import 'mrz_camera_guide.dart';
import 'mrz_parser.dart';

sealed class MrzCameraResult {
  const MrzCameraResult();
}

class MrzCaptured extends MrzCameraResult {
  const MrzCaptured(this.credentials);

  final MrzCredentials credentials;
}

class MrzManualEntry extends MrzCameraResult {
  const MrzManualEntry();
}

class MrzCameraScreen extends StatefulWidget {
  const MrzCameraScreen({super.key});

  @override
  State<MrzCameraScreen> createState() => _MrzCameraScreenState();
}

class _MrzCameraScreenState extends State<MrzCameraScreen>
    with WidgetsBindingObserver {
  static const _frameInterval = Duration(milliseconds: 350);
  static const _streamError =
      'Không quét tự động được. Hãy chụp thủ công hoặc nhập tay MRZ.';

  final _recognizer = TextRecognizer(script: TextRecognitionScript.latin);
  final _sinceFrame = Stopwatch();
  CameraController? _camera;
  Future<void> _cameraQueue = Future<void>.value();
  Future<void>? _recognition;
  MrzCameraGuide? _guide;
  MrzScanPhase _phase = MrzScanPhase.waiting;
  String? _message;
  Offset? _focusIndicator;
  Timer? _focusTimer;
  bool _active = true;
  bool _leaving = false;
  bool _capturing = false;
  bool _torch = false;
  int _generation = 0;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    unawaited(_scheduleCamera(_openCamera));
  }

  Future<void> _scheduleCamera(Future<void> Function() action) {
    // Serialize platform calls so a new session cannot start while the previous
    // one is still taking a picture, stopping its stream, or releasing CameraX.
    return _cameraQueue = _cameraQueue.then((_) => action());
  }

  bool get _canScan => mounted && _active && !_leaving;

  bool _isCurrent(CameraController camera, int generation) =>
      _canScan && identical(camera, _camera) && generation == _generation;

  Future<void> _openCamera() async {
    if (!_canScan || _camera != null) return;
    final generation = _generation;
    CameraController? pending;
    try {
      final cameras = await availableCameras();
      if (!_canScan || generation != _generation) return;
      final rear = cameras.where(
        (c) => c.lensDirection == CameraLensDirection.back,
      );
      if (rear.isEmpty) {
        setState(
          () => _message = 'Thiết bị không có camera sau. Hãy nhập tay MRZ.',
        );
        return;
      }
      final camera = pending = CameraController(
        rear.first,
        ResolutionPreset.high,
        enableAudio: false,
        imageFormatGroup: ImageFormatGroup.nv21,
      );
      await camera.initialize();
      try {
        await camera.setFocusMode(FocusMode.auto);
      } on CameraException {
        // Some cameras only support their default focus mode.
      }
      if (!_canScan || generation != _generation) return;
      setState(() {
        _camera = camera;
        _message = null;
        _phase = MrzScanPhase.waiting;
        _torch = false;
      });
      pending = null;
      await _startStream(camera);
    } on CameraException {
      if (_canScan && generation == _generation) {
        setState(
          () => _message =
              'Không mở được camera. Kiểm tra quyền Camera hoặc nhập tay MRZ.',
        );
      }
    } finally {
      if (pending != null) await _disposeCamera(pending);
    }
  }

  Future<void> _startStream(CameraController camera) async {
    final generation = _generation;
    if (!_isCurrent(camera, generation) || camera.value.isStreamingImages) {
      return;
    }
    try {
      await camera.startImageStream(
        (frame) => _scanFrame(camera, generation, frame),
      );
    } on CameraException {
      if (_isCurrent(camera, generation)) {
        setState(() => _message = _streamError);
      }
    }
  }

  Future<void> _closeCamera() async {
    final camera = _camera;
    if (camera == null) return;
    if (mounted) {
      setState(() {
        _camera = null;
        _focusIndicator = null;
      });
    } else {
      _camera = null;
    }
    await _disposeCamera(camera);
  }

  Future<void> _disposeCamera(CameraController camera) async {
    try {
      if (camera.value.isStreamingImages) await camera.stopImageStream();
    } on CameraException {
      // Disposal still releases the camera when the stream has already stopped.
    } finally {
      try {
        await camera.dispose();
      } on CameraException {
        // The platform may already have disconnected the controller.
      }
    }
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    final active = state == AppLifecycleState.resumed;
    if (_active == active) return;
    _active = active;
    _generation++;
    unawaited(_scheduleCamera(active ? _openCamera : _closeCamera));
  }

  void _scanFrame(CameraController camera, int generation, CameraImage frame) {
    final guide = _guide;
    if (guide == null ||
        guide.viewport.isEmpty ||
        !_isCurrent(camera, generation) ||
        _capturing ||
        _recognition != null ||
        (_sinceFrame.isRunning && _sinceFrame.elapsed < _frameInterval)) {
      return;
    }
    _sinceFrame
      ..reset()
      ..start();

    // CameraX reports YUV420 even when it sends one packed NV21 plane.
    if (frame.planes.length != 1) return;
    final plane = frame.planes.single;
    if (plane.bytes.length != frame.width * frame.height * 3 ~/ 2) return;
    final rawSize = Size(frame.width.toDouble(), frame.height.toDouble());
    final degrees =
        (camera.description.sensorOrientation -
            _orientationDegrees(camera.value.deviceOrientation) +
            360) %
        360;
    final rotation = InputImageRotationValue.fromRawValue(degrees);
    if (rotation == null) return;
    final uprightSize = degrees == 90 || degrees == 270
        ? rawSize.flipped
        : rawSize;
    final image = InputImage.fromBytes(
      bytes: plane.bytes,
      metadata: InputImageMetadata(
        size: rawSize,
        rotation: rotation,
        format: InputImageFormat.nv21,
        bytesPerRow: plane.bytesPerRow,
      ),
    );
    _recognition = _readFrame(
      camera,
      generation,
      image,
      guide.targetInImage(uprightSize),
    ).whenComplete(() => _recognition = null);
  }

  Future<void> _readFrame(
    CameraController camera,
    int generation,
    InputImage image,
    Rect target,
  ) async {
    try {
      final recognized = await _recognizer.processImage(image);
      if (!_isCurrent(camera, generation) || _capturing) return;
      final text = _targetText(recognized, target);
      final credentials = MrzParser.parse(text);
      if (credentials != null) {
        unawaited(_exit(MrzCaptured(credentials)));
      } else {
        final phase = text.isEmpty
            ? MrzScanPhase.waiting
            : MrzScanPhase.reading;
        if (phase != _phase || _message == _streamError) {
          setState(() {
            _phase = phase;
            if (_message == _streamError) _message = null;
          });
        }
      }
    } on PlatformException {
      if (_isCurrent(camera, generation) && _message != _streamError) {
        setState(() => _message = _streamError);
      }
    }
  }

  String _targetText(RecognizedText recognized, Rect target) {
    final lines =
        recognized.blocks
            .expand((block) => block.lines)
            .where((line) => target.contains(line.boundingBox.center))
            .toList()
          ..sort(
            (a, b) =>
                a.boundingBox.center.dy.compareTo(b.boundingBox.center.dy),
          );
    final result = <String>[];
    var index = 0;
    while (index < lines.length) {
      final first = lines[index++];
      final row = [first];
      final box = first.boundingBox;
      // ML Kit can split a row into several fragments at whitespace.
      while (index < lines.length &&
          lines[index].boundingBox.center.dy - box.center.dy < box.height / 2) {
        row.add(lines[index++]);
      }
      row.sort((a, b) => a.boundingBox.left.compareTo(b.boundingBox.left));
      result.add(row.map((line) => line.text).join());
    }
    return result.join('\n');
  }

  void _capture(CameraController camera) {
    if (_capturing || !_canScan) return;
    final generation = _generation;
    setState(() {
      _capturing = true;
      _message = null;
    });
    unawaited(
      _scheduleCamera(() async {
        XFile? photo;
        MrzCredentials? credentials;
        try {
          if (!_isCurrent(camera, generation)) return;
          if (camera.value.isStreamingImages) await camera.stopImageStream();
          await _recognition;
          if (!_isCurrent(camera, generation)) return;
          photo = await camera.takePicture();
          if (!_isCurrent(camera, generation)) return;
          final text = await _recognizer.processImage(
            InputImage.fromFilePath(photo.path),
          );
          credentials = MrzParser.parse(text.text);
          if (credentials == null && _isCurrent(camera, generation)) {
            setState(
              () => _message =
                  'Chưa đọc đủ ba dòng MRZ hợp lệ. Đặt thẻ phẳng và thử lại.',
            );
          }
        } on PlatformException {
          _showCaptureError(camera, generation);
        } on CameraException {
          _showCaptureError(camera, generation);
        } finally {
          if (photo != null) {
            try {
              await File(photo.path).delete();
            } on FileSystemException {
              // The temporary file may already have been cleaned up.
            }
          }
          _capturing = false;
          if (mounted && !_leaving) {
            setState(() => _phase = MrzScanPhase.waiting);
          }
          if (_isCurrent(camera, generation)) {
            if (credentials != null) {
              unawaited(_exit(MrzCaptured(credentials)));
            } else {
              await _startStream(camera);
            }
          }
        }
      }),
    );
  }

  void _showCaptureError(CameraController camera, int generation) {
    if (_isCurrent(camera, generation)) {
      setState(
        () =>
            _message = 'Không đọc được ảnh MRZ. Hãy thử lại hoặc nhập tay MRZ.',
      );
    }
  }

  void _toggleTorch(CameraController camera) {
    final generation = _generation;
    unawaited(
      _scheduleCamera(() async {
        if (!_isCurrent(camera, generation) || _capturing) return;
        final enabled = !_torch;
        try {
          await camera.setFlashMode(enabled ? FlashMode.torch : FlashMode.off);
          if (_isCurrent(camera, generation)) setState(() => _torch = enabled);
        } on CameraException {
          if (_isCurrent(camera, generation)) {
            setState(() => _message = 'Không đổi được trạng thái đèn flash.');
          }
        }
      }),
    );
  }

  void _focus(CameraController camera, Offset point, MrzCameraGuide guide) {
    if (_capturing || !_canScan || !guide.card.contains(point)) return;
    final generation = _generation;
    final preview = _uprightPreviewSize(camera.value);
    final visible = guide.visibleImageRect(preview);
    final normalized = Offset(
      (visible.left + point.dx / guide.viewport.width * visible.width) /
          preview.width,
      (visible.top + point.dy / guide.viewport.height * visible.height) /
          preview.height,
    );
    unawaited(
      _scheduleCamera(() async {
        if (!_isCurrent(camera, generation) || _capturing) return;
        try {
          await camera.setFocusPoint(normalized);
          if (!_isCurrent(camera, generation)) return;
          _focusTimer?.cancel();
          setState(() => _focusIndicator = point);
          _focusTimer = Timer(const Duration(milliseconds: 700), () {
            if (mounted) setState(() => _focusIndicator = null);
          });
        } on CameraException {
          if (_isCurrent(camera, generation)) {
            setState(
              () => _message =
                  'Chạm lấy nét chưa khả dụng. Camera sẽ tự lấy nét.',
            );
          }
        }
      }),
    );
  }

  Future<void> _exit(MrzCameraResult result) async {
    if (!_canScan) return;
    setState(() {
      _leaving = true;
      _message = null;
      if (result is MrzCaptured) _phase = MrzScanPhase.valid;
    });
    if (result is MrzCaptured) {
      unawaited(HapticFeedback.mediumImpact());
      await Future<void>.delayed(const Duration(milliseconds: 200));
    }
    await _scheduleCamera(_closeCamera);
    if (mounted && ModalRoute.of(context)?.isCurrent == true) {
      Navigator.of(context).pop(result);
    }
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    _active = false;
    _focusTimer?.cancel();
    unawaited(
      _scheduleCamera(() async {
        await _closeCamera();
        await _recognition;
        await _recognizer.close();
      }),
    );
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final camera = _camera;
    final status = switch (_phase) {
      MrzScanPhase.waiting => 'Căn 3 dòng mã ở mặt sau CCCD vào khung dưới',
      MrzScanPhase.reading => 'Đang nhận diện mã MRZ… giữ yên thẻ',
      MrzScanPhase.valid => 'Đã đọc mã MRZ. Đang chuyển sang bước NFC…',
    };
    final statusText = _message ?? (_capturing ? 'Đang chụp và đọc ảnh MRZ…' : status);
    final isError = _message != null;

    return Scaffold(
      backgroundColor: Colors.black,
      appBar: AppBar(
        backgroundColor: const Color(0xFF0F172A),
        foregroundColor: Colors.white,
        title: const Text('Quét MRZ mặt sau CCCD'),
        actions: [
          IconButton(
            tooltip: _torch ? 'Tắt đèn flash' : 'Bật đèn flash',
            onPressed: camera == null || _capturing || _leaving
                ? null
                : () => _toggleTorch(camera),
            icon: Icon(_torch ? Icons.flash_on : Icons.flash_off),
          ),
        ],
      ),
      body: SafeArea(
        child: Column(
          children: [
            Expanded(
              child: LayoutBuilder(
                builder: (context, previewConstraints) {
                  final guide = MrzCameraGuide(previewConstraints.biggest);
                  return _preview(camera, guide);
                },
              ),
            ),
            Container(
              width: double.infinity,
              color: const Color(0xFF0F172A),
              padding: const EdgeInsets.fromLTRB(16, 14, 16, 16),
              child: Column(
                mainAxisSize: MainAxisSize.min,
                children: [
                  Semantics(
                    liveRegion: true,
                    child: Container(
                      width: double.infinity,
                      padding: const EdgeInsets.symmetric(
                        horizontal: 12,
                        vertical: 10,
                      ),
                      decoration: BoxDecoration(
                        color: isError
                            ? const Color(0xFF451A1A)
                            : const Color(0xFF1E293B),
                        borderRadius: BorderRadius.circular(10),
                        border: Border.all(
                          color: isError
                              ? Colors.redAccent.withValues(alpha: 0.5)
                              : _phase.color.withValues(alpha: 0.4),
                        ),
                      ),
                      child: Row(
                        children: [
                          Container(
                            width: 10,
                            height: 10,
                            decoration: BoxDecoration(
                              shape: BoxShape.circle,
                              color: isError ? Colors.redAccent : _phase.color,
                            ),
                          ),
                          const SizedBox(width: 10),
                          Expanded(
                            child: Text(
                              statusText,
                              style: const TextStyle(
                                color: Colors.white,
                                fontSize: 13.5,
                                height: 1.35,
                              ),
                              maxLines: 2,
                              overflow: TextOverflow.ellipsis,
                            ),
                          ),
                        ],
                      ),
                    ),
                  ),
                  const SizedBox(height: 12),
                  Row(
                    children: [
                      Expanded(
                        child: OutlinedButton.icon(
                          style: OutlinedButton.styleFrom(
                            foregroundColor: Colors.white,
                            side: const BorderSide(color: Color(0xFF475569)),
                            padding: const EdgeInsets.symmetric(vertical: 12),
                          ),
                          onPressed: _leaving
                              ? null
                              : () => _exit(const MrzManualEntry()),
                          icon: const Icon(Icons.keyboard_alt_outlined, size: 18),
                          label: const Text('Nhập tay MRZ'),
                        ),
                      ),
                      const SizedBox(width: 10),
                      Expanded(
                        child: FilledButton.icon(
                          style: FilledButton.styleFrom(
                            padding: const EdgeInsets.symmetric(vertical: 12),
                          ),
                          onPressed: camera == null || _capturing || _leaving
                              ? null
                              : () => _capture(camera),
                          icon: _capturing
                              ? const SizedBox(
                                  width: 16,
                                  height: 16,
                                  child: CircularProgressIndicator(
                                    strokeWidth: 2,
                                    color: Colors.white,
                                  ),
                                )
                              : const Icon(Icons.photo_camera_outlined, size: 18),
                          label: Text(_capturing ? 'Đang xử lý…' : 'Chụp thủ công'),
                        ),
                      ),
                    ],
                  ),
                ],
              ),
            ),
          ],
        ),
      ),
    );
  }

  Widget _preview(CameraController? camera, MrzCameraGuide guide) {
    _guide = guide;
    final hintTop = (guide.card.top - 44).clamp(12.0, double.infinity);
    return ColoredBox(
      color: Colors.black,
      child: camera == null
          ? Center(
              child: _message == null && !_leaving
                  ? const CircularProgressIndicator(color: Colors.white)
                  : const SizedBox.shrink(),
            )
          : GestureDetector(
              onTapUp: (tap) => _focus(camera, tap.localPosition, guide),
              child: Stack(
                fit: StackFit.expand,
                children: [
                  ValueListenableBuilder<CameraValue>(
                    valueListenable: camera,
                    builder: (_, value, child) {
                      final size = _uprightPreviewSize(value);
                      return ClipRect(
                        child: FittedBox(
                          fit: BoxFit.cover,
                          child: SizedBox(
                            width: size.width,
                            height: size.height,
                            child: child,
                          ),
                        ),
                      );
                    },
                    child: CameraPreview(camera),
                  ),
                  IgnorePointer(
                    child: CustomPaint(
                      painter: MrzCameraGuidePainter(guide, _phase),
                    ),
                  ),
                  Positioned(
                    top: hintTop,
                    left: 20,
                    right: 20,
                    child: IgnorePointer(
                      child: Center(
                        child: Container(
                          padding: const EdgeInsets.symmetric(
                            horizontal: 12,
                            vertical: 6,
                          ),
                          decoration: BoxDecoration(
                            color: Colors.black.withValues(alpha: 0.62),
                            borderRadius: BorderRadius.circular(20),
                          ),
                          child: const Text(
                            'Mặt sau CCCD • Chạm vào thẻ để lấy nét',
                            style: TextStyle(
                              color: Colors.white,
                              fontSize: 12.5,
                              fontWeight: FontWeight.w500,
                            ),
                          ),
                        ),
                      ),
                    ),
                  ),
                  Positioned(
                    left: guide.target.left + 6,
                    top: guide.target.top - 18,
                    child: IgnorePointer(
                      child: Container(
                        padding: const EdgeInsets.symmetric(
                          horizontal: 6,
                          vertical: 2,
                        ),
                        decoration: BoxDecoration(
                          color: Colors.black.withValues(alpha: 0.65),
                          borderRadius: BorderRadius.circular(4),
                        ),
                        child: Text(
                          'Vùng 3 dòng MRZ',
                          style: TextStyle(
                            color: _phase.color,
                            fontSize: 11,
                            fontWeight: FontWeight.w600,
                          ),
                        ),
                      ),
                    ),
                  ),
                  if (_focusIndicator case final point?)
                    Positioned(
                      left: point.dx - 18,
                      top: point.dy - 18,
                      child: IgnorePointer(
                        child: Container(
                          width: 36,
                          height: 36,
                          decoration: BoxDecoration(
                            shape: BoxShape.circle,
                            border: Border.all(color: Colors.amber, width: 2),
                          ),
                        ),
                      ),
                    ),
                ],
              ),
            ),
    );
  }
}

int _orientationDegrees(DeviceOrientation orientation) => switch (orientation) {
  DeviceOrientation.portraitUp => 0,
  DeviceOrientation.landscapeLeft => 90,
  DeviceOrientation.portraitDown => 180,
  DeviceOrientation.landscapeRight => 270,
};

Size _uprightPreviewSize(CameraValue value) {
  final raw = value.previewSize!;
  final degrees = _orientationDegrees(value.deviceOrientation);
  return degrees == 0 || degrees == 180 ? raw.flipped : raw;
}
