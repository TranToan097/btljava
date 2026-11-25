/* @module-note: Dieu phoi luong tra hang, bo dem 180s va co che tu thu lai khi ket dia */
package com.fruitvending.desktop;

import com.fruitvending.hardware.Esp32Manager;
import com.fruitvending.payment.QrCodeUtil;
import com.fruitvending.service.NetworkUtil;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.image.BufferedImage;
import java.io.File;
import java.net.URI;
import java.util.List;

/**
 * Cua so dieu khien PC gon nhe bang Swing:
 * Hien thi trang thai server, ma QR ket noi Mobile qua Wi-Fi va nut mo Kiosk cam ung.
 */
public class PcLauncherFrame extends JFrame {
    private final int port;
    private final Esp32Manager esp32Manager;
    private final Runnable onShutdownRequested;

    public PcLauncherFrame(int port, Esp32Manager esp32Manager, Runnable onShutdownRequested) {
        super("Máy Bán Trái Cây Tự Động — PC Launcher");
        this.port = port;
        this.esp32Manager = esp32Manager;
        this.onShutdownRequested = onShutdownRequested;
        buildUi();
    }

    private void buildUi() {
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setSize(480, 560);
        setLocationRelativeTo(null);
        setResizable(false);

        JPanel root = new JPanel(new BorderLayout(12, 12));
        root.setBorder(BorderFactory.createEmptyBorder(16, 18, 16, 18));
        root.setBackground(new Color(247, 250, 248));

        JLabel title = new JLabel("Máy Bán Trái Cây Tự Động", SwingConstants.CENTER);
        title.setFont(new Font("SansSerif", Font.BOLD, 20));
        title.setForeground(new Color(22, 101, 52));
        root.add(title, BorderLayout.NORTH);

        JPanel center = new JPanel();
        center.setLayout(new BoxLayout(center, BoxLayout.Y_AXIS));
        center.setOpaque(false);

        String kioskUrl = NetworkUtil.buildKioskUrl(port);
        String mobileUrl = NetworkUtil.buildMobileUrl(port);

        String espStatus = esp32Manager.isConnected()
                ? "Đã kết nối (" + esp32Manager.getPortInfo() + ")"
                : "Chưa kết nối";

        JLabel infoLabel = new JLabel(
                "<html><div style='text-align:center;'>"
                        + "<b>Server đang chạy:</b> " + kioskUrl + "<br>"
                        + "<b>Kết nối ESP32 (USB Serial):</b> " + espStatus + "<br>"
                        + "<b>Tài khoản Admin mặc định:</b> admin / admin123"
                        + "</div></html>",
                SwingConstants.CENTER
        );
        infoLabel.setAlignmentX(CENTER_ALIGNMENT);
        center.add(infoLabel);
        center.add(Box.createVerticalStrut(14));

        BufferedImage qrImg = QrCodeUtil.generateQrImage(mobileUrl, 210);
        JLabel qrLabel = new JLabel(new ImageIcon(qrImg));
        qrLabel.setAlignmentX(CENTER_ALIGNMENT);
        qrLabel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(209, 213, 219), 1),
                BorderFactory.createEmptyBorder(8, 8, 8, 8)
        ));
        qrLabel.setOpaque(true);
        qrLabel.setBackground(Color.WHITE);
        center.add(qrLabel);
        center.add(Box.createVerticalStrut(8));

        JLabel mobileHint = new JLabel(
                "<html><div style='text-align:center;'>Quét QR bằng điện thoại cùng Wi-Fi để mở Mobile Admin:<br><b>"
                        + mobileUrl + "</b></div></html>",
                SwingConstants.CENTER
        );
        mobileHint.setAlignmentX(CENTER_ALIGNMENT);
        center.add(mobileHint);

        root.add(center, BorderLayout.CENTER);

        JPanel buttons = new JPanel(new GridLayout(3, 1, 8, 8));
        buttons.setOpaque(false);

        JButton openKioskBtn = new JButton("Mở Giao Diện Bán Hàng (Kiosk Cảm Ứng)");
        openKioskBtn.setFont(new Font("SansSerif", Font.BOLD, 14));
        openKioskBtn.setBackground(new Color(22, 163, 74));
        openKioskBtn.setForeground(Color.WHITE);
        openKioskBtn.setFocusPainted(false);
        openKioskBtn.setPreferredSize(new Dimension(400, 42));
        openKioskBtn.addActionListener(e -> openKioskBrowser(kioskUrl));

        JButton openMobilePreviewBtn = new JButton("Mở Giao Diện Quản Trị Trên Trình Duyệt PC");
        openMobilePreviewBtn.setFont(new Font("SansSerif", Font.PLAIN, 13));
        openMobilePreviewBtn.setFocusPainted(false);
        openMobilePreviewBtn.addActionListener(e -> openStandardBrowser("http://localhost:" + port + "/mobile"));

        JButton exitBtn = new JButton("Dừng Server & Thoát");
        exitBtn.setFont(new Font("SansSerif", Font.PLAIN, 13));
        exitBtn.setForeground(new Color(185, 28, 28));
        exitBtn.setFocusPainted(false);
        exitBtn.addActionListener(e -> dispose());

        buttons.add(openKioskBtn);
        buttons.add(openMobilePreviewBtn);
        buttons.add(exitBtn);
        root.add(buttons, BorderLayout.SOUTH);

        setContentPane(root);
        addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosed(java.awt.event.WindowEvent e) {
                if (onShutdownRequested != null) {
                    onShutdownRequested.run();
                }
            }
        });
    }

    public static void openKioskBrowser(String url) {
        List<String> browserCandidates = List.of(
                "C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe",
                "C:\\Program Files\\Microsoft\\Edge\\Application\\msedge.exe",
                "C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe",
                "C:\\Program Files (x86)\\Google\\Chrome\\Application\\chrome.exe"
        );
        for (String exe : browserCandidates) {
            if (new File(exe).exists()) {
                try {
                    new ProcessBuilder(exe, "--app=" + url).start();
                    return;
                } catch (Exception ignored) {
                }
            }
        }
        openStandardBrowser(url);
    }

    private static void openStandardBrowser(String url) {
        try {
            if (Desktop.isDesktopSupported()) {
                Desktop.getDesktop().browse(URI.create(url));
            }
        } catch (Exception ex) {
            SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(
                    null,
                    "Hãy mở trình duyệt và truy cập: " + url,
                    "Thông báo",
                    JOptionPane.INFORMATION_MESSAGE
            ));
        }
    }
}
