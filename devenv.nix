{ pkgs, ... }:

{
  # Clojure toolchain for developing the differ.
  packages = with pkgs; [
    clojure
    leiningen   # project.clj drives tests through lein
    clj-kondo
    clojure-lsp
    nodejs      # runs the cljs tests, see test/differ/test_runner.cljs
  ];

  languages.java = {
    enable = true;
    jdk.package = pkgs.jdk;
  };
}
