import 'dart:io';
import 'dart:typed_data';

import 'package:camera/camera.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../core/permissions/permission_service.dart';

/// Captures a single front-camera image in memory and immediately deletes the
/// temporary file from disk so no face photo is persisted on the device.
class FaceCaptureScreen extends ConsumerStatefulWidget {
  final String title;

  const FaceCaptureScreen({super.key, this.title = 'Chụp ảnh khuôn mặt'});

  @override
  ConsumerState<FaceCaptureScreen> createState() => _FaceCaptureScreenState();
}

class _FaceCaptureScreenState extends ConsumerState<FaceCaptureScreen>
    with WidgetsBindingObserver {
  CameraController? _controller;
  bool _initializing = true;
  bool _capturing = false;
  String? _error;
  bool _showOpenSettings = false;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _initCamera();
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    _controller?.dispose();
    super.dispose();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    final controller = _controller;
    if (controller == null || !controller.value.isInitialized) return;
    if (state == AppLifecycleState.inactive || state == AppLifecycleState.paused) {
      controller.dispose();
      _controller = null;
    } else if (state == AppLifecycleState.resumed) {
      _initCamera();
    }
  }

  Future<void> _initCamera() async {
    setState(() {
      _initializing = true;
      _error = null;
      _showOpenSettings = false;
    });

    final perm = await ref.read(permissionServiceProvider).requestCamera();
    if (perm != AppPermissionResult.granted) {
      if (!mounted) return;
      setState(() {
        _initializing = false;
        _error = perm == AppPermissionResult.permanentlyDenied
            ? 'Quyền Camera đã bị từ chối vĩnh viễn. Vui lòng mở Cài đặt để cấp quyền.'
            : 'Cần cấp quyền Camera để chụp ảnh khuôn mặt.';
        _showOpenSettings = perm == AppPermissionResult.permanentlyDenied;
      });
      return;
    }

    try {
      final cameras = await availableCameras();
      if (cameras.isEmpty) {
        if (!mounted) return;
        setState(() {
          _initializing = false;
          _error = 'Không tìm thấy camera trên thiết bị.';
        });
        return;
      }

      final front = cameras.firstWhere(
        (c) => c.lensDirection == CameraLensDirection.front,
        orElse: () => cameras.first,
      );

      final controller = CameraController(
        front,
        ResolutionPreset.medium,
        enableAudio: false,
      );
      await controller.initialize();
      if (!mounted) {
        await controller.dispose();
        return;
      }
      setState(() {
        _controller = controller;
        _initializing = false;
      });
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _initializing = false;
        _error = 'Không thể khởi tạo camera: $e';
      });
    }
  }

  Future<void> _capture() async {
    final controller = _controller;
    if (controller == null || !controller.value.isInitialized || _capturing) return;

    setState(() => _capturing = true);
    XFile? file;
    try {
      file = await controller.takePicture();
      final Uint8List bytes = await file.readAsBytes();
      if (mounted) {
        Navigator.of(context).pop<Uint8List>(bytes);
      }
    } catch (e) {
      if (mounted) {
        setState(() {
          _capturing = false;
          _error = 'Chụp ảnh thất bại: $e';
        });
      }
    } finally {
      if (file != null) {
        try {
          final tempFile = File(file.path);
          if (await tempFile.exists()) {
            await tempFile.delete();
          }
        } catch (_) {}
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    final controller = _controller;

    return Scaffold(
      appBar: AppBar(title: Text(widget.title)),
      body: _initializing
          ? const Center(child: CircularProgressIndicator())
          : _error != null
              ? Padding(
                  padding: const EdgeInsets.all(24),
                  child: Column(
                    mainAxisAlignment: MainAxisAlignment.center,
                    children: [
                      const Icon(Icons.videocam_off_outlined, size: 56, color: Colors.red),
                      const SizedBox(height: 16),
                      Text(_error!, textAlign: TextAlign.center),
                      const SizedBox(height: 16),
                      if (_showOpenSettings)
                        FilledButton(
                          onPressed: () => ref.read(permissionServiceProvider).openSettings(),
                          child: const Text('Mở Cài đặt ứng dụng'),
                        )
                      else
                        OutlinedButton(
                          onPressed: _initCamera,
                          child: const Text('Thử lại'),
                        ),
                    ],
                  ),
                )
              : Column(
                  children: [
                    Expanded(
                      child: Stack(
                        alignment: Alignment.center,
                        children: [
                          if (controller != null && controller.value.isInitialized)
                            CameraPreview(controller),
                          Container(
                            width: 240,
                            height: 300,
                            decoration: BoxDecoration(
                              border: Border.all(color: Colors.white70, width: 2.5),
                              borderRadius: BorderRadius.circular(140),
                            ),
                          ),
                        ],
                      ),
                    ),
                    Padding(
                      padding: const EdgeInsets.all(20),
                      child: Column(
                        children: [
                          const Text(
                            'Đặt khuôn mặt vào giữa khung hình ở nơi đủ ánh sáng.',
                            textAlign: TextAlign.center,
                          ),
                          const SizedBox(height: 12),
                          FilledButton.icon(
                            onPressed: _capturing ? null : _capture,
                            style: FilledButton.styleFrom(
                              minimumSize: const Size.fromHeight(48),
                            ),
                            icon: _capturing
                                ? const SizedBox(
                                    width: 18,
                                    height: 18,
                                    child: CircularProgressIndicator(strokeWidth: 2),
                                  )
                                : const Icon(Icons.camera_alt_outlined),
                            label: Text(_capturing ? 'Đang xử lý...' : 'Chụp ảnh'),
                          ),
                        ],
                      ),
                    ),
                  ],
                ),
    );
  }
}
